"""Fail-closed release prerequisites. Read-only Git/GitHub queries; no publication."""
import json
import os
import re
import subprocess
from urllib.parse import urlencode
from urllib.request import HTTPRedirectHandler, Request, build_opener


SEMVER = re.compile(r'(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)')
SHA = re.compile(r'[0-9a-f]{40}')
VERIFY = 'verify.yml'
BUILD = 'build-release.yml'
PAGE_SIZE = 100
MAX_TAG_PAGES = 10


def command(*args):
    return subprocess.check_output(args, text=True).strip()


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def github_api(endpoint):
    request = Request(f'https://api.github.com/repos/{endpoint}', headers={
        'Accept': 'application/vnd.github+json',
        'X-GitHub-Api-Version': '2022-11-28',
        'Authorization': f'Bearer {os.environ["GH_TOKEN"]}',
    })
    # Use the guest's HTTPS proxy and system TLS trust. Never forward the token.
    with build_opener(NoRedirect()).open(request, timeout=15) as response:
        return json.load(response)


def current_main(repository):
    return github_api(f'{repository}/commits/main')['sha']


def remote_tag_commit(repository, version):
    # Match the infra consumer: resolve lightweight and annotated tags to commits.
    ref = github_api(f'{repository}/git/ref/tags/{version}')
    if ref['ref'] != f'refs/tags/{version}':
        raise ValueError('Unexpected release tag ref')
    obj = ref['object']
    for _ in range(4):
        if obj['type'] == 'commit':
            break
        if obj['type'] != 'tag' or not SHA.fullmatch(obj['sha']):
            raise ValueError('Unsupported release tag object')
        obj = github_api(f'{repository}/git/tags/{obj["sha"]}')['object']
    if obj['type'] != 'commit' or not SHA.fullmatch(obj['sha']):
        raise ValueError('Invalid release tag target')
    return obj['sha']


def require_remote_tag(repository, sha, version):
    if remote_tag_commit(repository, version) != sha:
        raise ValueError('Remote release tag does not point to the selected revision')
    matching = []
    seen = set()
    for page in range(1, MAX_TAG_PAGES + 1):
        tags = github_api(f'{repository}/tags?per_page={PAGE_SIZE}&page={page}')
        if not isinstance(tags, list) or len(tags) > PAGE_SIZE:
            raise ValueError('Incomplete remote tag inventory')
        for tag in tags:
            name, commit = tag['name'], tag['commit']['sha']
            if not isinstance(name, str) or name in seen or not SHA.fullmatch(commit):
                raise ValueError('Invalid remote tag inventory')
            seen.add(name)
            if SEMVER.fullmatch(name) and commit == sha:
                matching.append(name)
        if len(tags) < PAGE_SIZE:
            break
    else:
        raise ValueError('Remote tag inventory bound exceeded')
    if matching != [version]:
        raise ValueError('Expected exactly one remote release version tag on this revision')
    # Also reject a selected ref that changes while its inventory is being read.
    if remote_tag_commit(repository, version) != sha:
        raise ValueError('Remote release tag changed during validation')


def workflow_runs(repository, sha, workflow):
    query = urlencode(dict(branch='main', event='workflow_dispatch', head_sha=sha, per_page=PAGE_SIZE))
    endpoint = f'{repository}/actions/workflows/{workflow}/runs?{query}'
    first = github_api(f'{endpoint}&page=1')
    total = first['total_count']
    # GitHub caps filtered searches at 1,000 results. At the cap the
    # inventory cannot prove that there are no additional matching runs.
    if type(total) is not int or not 0 <= total < 1000:
        raise ValueError('Incomplete workflow run inventory')
    runs = []
    for offset in range(0, max(1, total), PAGE_SIZE):
        page = first if offset == 0 else github_api(f'{endpoint}&page={offset // PAGE_SIZE + 1}')
        rows = page['workflow_runs']
        if (page['total_count'] != total or not isinstance(rows, list)
                or len(rows) != min(PAGE_SIZE, total - offset)):
            raise ValueError('Incomplete workflow run inventory')
        runs.extend(rows)
    if len({run['id'] for run in runs}) != total:
        raise ValueError('Incomplete workflow run inventory')
    for run in runs:
        require_run_identity(run, repository, sha, workflow)
    return runs


def require_run_identity(run, repository, sha, workflow):
    if (run['head_sha'] != sha or run['head_branch'] != 'main'
            or run['event'] != 'workflow_dispatch'
            or run['repository']['full_name'] != repository
            or run['head_repository']['full_name'] != repository
            or run['path'].split('@', 1)[0] != f'.github/workflows/{workflow}'
            or type(run['id']) is not int or run['id'] < 1
            or type(run['run_number']) is not int or run['run_number'] < 1
            or type(run['run_attempt']) is not int or run['run_attempt'] < 1):
        raise ValueError(f'Unexpected run identity for {workflow}')


def successful(run):
    return run['status'] == 'completed' and run['conclusion'] == 'success'


def require_no_successful_build(repository, sha):
    for run in workflow_runs(repository, sha, BUILD):
        if successful(run):
            raise ValueError('A successful Build release already exists for this revision')
        # The runs endpoint reports the latest attempt. A rerun can hide an
        # earlier success, including while the current gate is still running.
        for number in range(1, run['run_attempt']):
            attempt = github_api(f'{repository}/actions/runs/{run["id"]}/attempts/{number}')
            require_run_identity(attempt, repository, sha, BUILD)
            if (attempt['id'] != run['id'] or attempt['run_number'] != run['run_number']
                    or attempt['run_attempt'] != number or attempt['status'] != 'completed'):
                raise ValueError('Unexpected Build release attempt')
            if successful(attempt):
                raise ValueError('A successful Build release already exists for this revision')


def validate(repository, ref, sha, version):
    if ref != 'refs/heads/main' or not SHA.fullmatch(sha) or current_main(repository) != sha:
        raise ValueError('Release requires the exact current main revision')
    if not SEMVER.fullmatch(version):
        raise ValueError('Expected a plain X.Y.Z release version')
    tags = command('git', 'tag', '--points-at', sha).splitlines()
    if [tag for tag in tags if SEMVER.fullmatch(tag)] != [version]:
        raise ValueError('Expected exactly one release version tag on this revision')

    runs = workflow_runs(repository, sha, VERIFY)
    if not runs:
        raise ValueError(f'Missing manual {VERIFY} on exact main')
    # A failed/cancelled/in-progress newer run must not be hidden by an older success.
    latest = max(runs, key=lambda run: (run['run_number'], run['run_attempt']))
    if (latest.get('actor', {}).get('login') != 'Oleg520'
            or latest.get('triggering_actor', {}).get('login') != 'Oleg520'):
        raise ValueError('Latest manual Verify must be owner-dispatched')
    if not successful(latest):
        raise ValueError(f'Latest manual {VERIFY} on exact main is not successful')
    print(f'{VERIFY}: qualified by run {latest["id"]}, attempt {latest["run_attempt"]}')

    require_no_successful_build(repository, sha)
    # Checkout-local tags bind the build, but do not reflect later remote edits.
    # Both pre-build and pre-upload gates must query GitHub again.
    require_remote_tag(repository, sha, version)
    if current_main(repository) != sha:
        raise ValueError('Main advanced during release validation')


def main():
    if (os.environ['GITHUB_REPOSITORY'] != 'Oleg520/java-collections-vizualizer'
            or os.environ['GITHUB_ACTOR'] != 'Oleg520'
            or os.environ['GITHUB_TRIGGERING_ACTOR'] != 'Oleg520'
            or os.environ['GITHUB_EVENT_NAME'] != 'workflow_dispatch'):
        raise SystemExit('Release requires owner manual dispatch')
    sha = os.environ['GITHUB_SHA']
    if command('git', 'rev-parse', 'HEAD') != sha:
        raise SystemExit('Checked-out commit does not match the release SHA')
    validate(os.environ['GITHUB_REPOSITORY'], os.environ['GITHUB_REF'], sha, os.environ['VERSION'])


if __name__ == '__main__':
    main()
