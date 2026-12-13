#!/usr/bin/env python3
"""Package verified application bytes; no delivery credentials or infrastructure."""
import gzip
import hashlib
import io
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tarfile
from urllib.parse import urlsplit
import zipfile

ROOT = Path(__file__).resolve().parents[1]


def origin(value):
    url = urlsplit(value)
    if (url.scheme != 'https' or not url.hostname or url.username or url.password
            or url.path or url.query or url.fragment
            or any(c.isspace() or ord(c) < 32 for c in value)):
        raise ValueError('Expected an HTTPS API origin without trailing slash')
    return value


def build_manifest(sha, version, api_origin, files):
    if not re.fullmatch(r'[a-f0-9]{40}', sha) or not re.fullmatch(
            r'(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)', version):
        raise ValueError('Expected exact release identity')
    return {'schema': 1, 'repository': 'Oleg520/java-collections-vizualizer',
            'sha': sha, 'version': version, 'api_origin': origin(api_origin),
            'files': {name: {'sha256': hashlib.sha256(data).hexdigest(), 'size': len(data)}
                      for name, data in files.items()}}


def add_frontend_file(archive, name, content):
    entry = tarfile.TarInfo(name)
    entry.mode = 0o644
    entry.size = len(content)
    archive.addfile(entry, io.BytesIO(content))


def check_browser_notices(dist):
    notices = dist / 'licenses.txt'
    if (not notices.is_file() or not notices.read_text().strip()
            or '/licenses.txt' not in (dist / 'index.html').read_text()):
        raise ValueError('Missing browser license notices or link')


def package_frontend(dist, destination):
    with tarfile.open(destination, 'w') as archive:
        for path in sorted(dist.rglob('*')):
            if path.is_symlink() or not (path.is_file() or path.is_dir()):
                raise ValueError('Unexpected frontend output type')
            if path.is_dir():
                continue
            relative = path.relative_to(dist)
            name = relative.as_posix()
            content = path.read_bytes()
            add_frontend_file(archive, name, content)
            if relative.parts[0] != 'assets' or path.suffix not in ('.js', '.css'):
                continue
            for suffix in ('.gz', '.zst'):
                sidecar = dist / (name + suffix)
                if sidecar.exists() or sidecar.is_symlink():
                    raise ValueError(f'Unexpected precompressed frontend output: {name}{suffix}')
            compressed = io.BytesIO()
            with gzip.GzipFile(filename='', mode='wb', fileobj=compressed, mtime=0) as stream:
                stream.write(content)
            add_frontend_file(archive, name + '.gz', compressed.getvalue())
            zstd = subprocess.run(['zstd', '-q', '-12', '--single-thread', '-c'], input=content,
                                  stdout=subprocess.PIPE, check=True, timeout=30)
            add_frontend_file(archive, name + '.zst', zstd.stdout)


def main():
    api_origin = origin(os.environ['VITE_API_URL'])
    version = subprocess.check_output(['sh', 'scripts/require-frontend-release.sh'], cwd=ROOT, text=True).strip()
    sha = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip()
    jar = ROOT / Path(subprocess.check_output(['sh', 'scripts/backend-jar.sh'], cwd=ROOT, text=True).strip())
    with zipfile.ZipFile(jar) as archive:
        info = archive.read('META-INF/build-info.properties').decode()
        if [line for line in info.splitlines() if line.startswith('build.version=')] != ['build.version=' + version]:
            raise ValueError('JAR build-info version differs from release')
    output = ROOT / 'release-bundle'
    output.mkdir(exist_ok=False)
    shutil.copyfile(jar, output / 'backend.jar')
    dist = ROOT / 'frontend/dist'
    if (not (dist / 'index.html').is_file()
            or any((dist / name).exists() for name in ('404.html', '_redirects', '_worker.js', 'functions'))):
        raise ValueError('Unexpected static SPA output')
    check_browser_notices(dist)
    (dist / 'release.json').write_text(json.dumps({'sha': sha, 'version': version}) + '\n')
    package_frontend(dist, output / 'frontend.tar')
    files = {name: (output / name).read_bytes() for name in ('backend.jar', 'frontend.tar')}
    manifest = build_manifest(sha, version, api_origin, files)
    (output / 'release.json').write_text(json.dumps(manifest, sort_keys=True, indent=2) + '\n')


if __name__ == '__main__':
    main()
