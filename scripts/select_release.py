"""Select a release tag in the trusted workflow checkout, independently of source checkout."""
import os
from pathlib import Path
import subprocess
import sys

if __package__:
    from . import release_source as source
else:
    import release_source as source


def require_main(sha):
    if not source.SHA.fullmatch(sha):
        raise ValueError('Invalid source or dispatch SHA')
    compare = source.github_api(f'{source.REPOSITORY}/compare/{sha}...main')
    if compare['status'] not in {'ahead', 'identical'} or compare['merge_base_commit']['sha'] != sha:
        raise ValueError('Commit is outside main history')


def select(requested):
    if requested:
        if not source.SEMVER.fullmatch(requested):
            raise ValueError('Expected a plain X.Y.Z release version')
        version = requested
        listed_sha = None
    else:
        tags = {}
        for page in range(1, 11):
            entries = source.github_api(f'{source.REPOSITORY}/tags?per_page=100&page={page}')
            if not isinstance(entries, list) or len(entries) > 100:
                raise ValueError('Invalid tag inventory')
            for tag in entries:
                name = tag['name']
                if source.SEMVER.fullmatch(name):
                    sha = tag['commit']['sha']
                    if name in tags or not source.SHA.fullmatch(sha):
                        raise ValueError('Duplicate or invalid release tag')
                    tags[name] = sha
            if len(entries) < 100:
                break
        else:
            raise ValueError('Tag inventory bound exceeded')
        if not tags:
            raise ValueError('No plain X.Y.Z release tags found')
        version = max(tags, key=lambda value: tuple(map(int, value.split('.'))))
        listed_sha = tags[version]
    sha = source.remote_tag_commit(version)
    if listed_sha is not None and sha != listed_sha:
        raise ValueError('Release tag changed during selection')
    require_main(sha)
    return version, sha


def check_dispatch():
    if os.environ['GITHUB_REF'] != 'refs/heads/main':
        raise ValueError('Release requires an exact main dispatch')
    dispatch_sha = os.environ['GITHUB_SHA']
    control = Path(__file__).resolve().parents[1]
    if subprocess.check_output(['git', '-C', str(control), 'rev-parse', 'HEAD'],
                               text=True).strip() != dispatch_sha:
        raise ValueError('Workflow checkout differs from dispatch SHA')
    require_main(dispatch_sha)


def main():
    check_dispatch()
    if sys.argv[1:] == ['--select']:
        version, sha = select(os.environ.get('REQUESTED_VERSION', ''))
        with open(os.environ['GITHUB_OUTPUT'], 'a', encoding='utf-8') as output:
            output.write(f'version={version}\nsha={sha}\n')
        with open(os.environ['GITHUB_ENV'], 'a', encoding='utf-8') as environment:
            environment.write(f'RELEASE_VERSION={version}\nRELEASE_SHA={sha}\n')
        print(f'Selected release {version} at {sha}')
    elif len(sys.argv) == 3 and sys.argv[1] == '--check':
        version, sha = os.environ['RELEASE_VERSION'], os.environ['RELEASE_SHA']
        os.chdir(sys.argv[2])
        source.validate('refs/tags/' + version, sha)
    else:
        raise ValueError('Expected --select or --check SOURCE_DIRECTORY')


if __name__ == '__main__':
    main()
