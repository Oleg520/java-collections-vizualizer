"""Bind the checked-out release to its exact remote tag and main history."""
import json
import os
import re
import subprocess
from urllib.request import HTTPRedirectHandler, Request, build_opener


SEMVER = re.compile(r'(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)')
SHA = re.compile(r'[0-9a-f]{40}')
REPOSITORY = 'Oleg520/java-collections-vizualizer'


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


def remote_tag_commit(version):
    ref = github_api(f'{REPOSITORY}/git/ref/tags/{version}')
    if ref['ref'] != f'refs/tags/{version}':
        raise ValueError('Unexpected release tag ref')
    obj = ref['object']
    for _ in range(5):
        if not SHA.fullmatch(obj['sha']):
            raise ValueError('Invalid release tag target')
        if obj['type'] == 'commit':
            return obj['sha']
        if obj['type'] != 'tag':
            break
        tag = github_api(f'{REPOSITORY}/git/tags/{obj["sha"]}')
        if tag['sha'] != obj['sha']:
            raise ValueError('Annotated release tag identity differs')
        obj = tag['object']
    raise ValueError('Release tag does not resolve to a commit')


def validate(ref, sha):
    if not SHA.fullmatch(sha) or command('git', 'rev-parse', 'HEAD') != sha:
        raise ValueError('Checked-out commit does not match the release SHA')
    version = ref.removeprefix('refs/tags/')
    if ref != f'refs/tags/{version}' or not SEMVER.fullmatch(version):
        raise ValueError('Expected a plain refs/tags/X.Y.Z')
    if remote_tag_commit(version) != sha:
        raise ValueError('Remote release tag does not point to the selected revision')
    compare = github_api(f'{REPOSITORY}/compare/{sha}...main')
    if (compare['status'] not in {'ahead', 'identical'}
            or compare['merge_base_commit']['sha'] != sha):
        raise ValueError('Release commit is outside main history')


if __name__ == '__main__':
    validate(os.environ['GITHUB_REF'], os.environ['GITHUB_SHA'])
