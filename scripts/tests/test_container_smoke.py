"""Regression coverage for Docker smoke ownership and error reporting."""
import contextlib
import importlib.util
import io
import json
from pathlib import Path
import subprocess
import unittest
from unittest.mock import patch

SPEC = importlib.util.spec_from_file_location('container_smoke', Path(__file__).parents[1] / 'check-container.py')
smoke = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(smoke)


class ContainerSmokeTests(unittest.TestCase):
    def test_run_uses_only_resource_ownership_labels_in_ci_and_locally(self):
        image = 'jcv-backend:test'
        image_labels = {'org.opencontainers.image.revision': 'revision',
                        'org.opencontainers.image.version': 'version',
                        'dev.collectionsviz.jar.sha256': 'digest',
                        'org.opencontainers.image.source': 'source'}
        for ci, expected in ((True, ['--label', 'dev.collectionsviz.ci-run=123-2']),
                             (False, [])):
            with self.subTest(ci=ci):
                commands = []

                def docker(*args):
                    commands.append(args)
                    if args[:2] == ('network', 'inspect'):
                        return json.dumps([{'IPAM': {'Config': [{'Gateway': '172.18.0.1'}]}}])
                    if args[:2] == ('image', 'inspect'):
                        return json.dumps([{'Config': {'Labels': image_labels}}])
                    if args[0] == 'run':
                        # Stop before real runtime checks; this fixture tests argv only.
                        raise subprocess.CalledProcessError(125, ['docker', *args])
                    return ''

                env = {'GITHUB_ACTIONS': 'true' if ci else 'false',
                       'GITHUB_RUN_ID': '123', 'GITHUB_RUN_ATTEMPT': '2'}
                argv = ['check-container.py', '--image', image, '--revision', 'revision',
                        '--version', 'version', '--jar-sha256', 'digest']
                with patch.dict(smoke.os.environ, env), patch('sys.argv', argv), \
                     patch.object(smoke, 'local_daemon'), patch.object(smoke, 'docker', side_effect=docker):
                    with self.assertRaises(subprocess.CalledProcessError):
                        smoke.main()
                network = next(command for command in commands if command[:2] == ('network', 'create'))
                self.assertEqual(list(network[2:-1]), expected)
                run = next(command for command in commands if command[0] == 'run')
                self.assertEqual(list(run[run.index('--network') + 2:run.index('--read-only')]), expected)
                self.assertEqual(run[-1], image)
                self.assertEqual(commands[-1], ('network', 'rm', network[-1]))

    def test_docker_failure_prints_stderr_and_preserves_exit_status(self):
        error = subprocess.CalledProcessError(125, ['docker', 'run'], stderr='docker: invalid reference format\n')
        output = io.StringIO()
        with patch.object(smoke.subprocess, 'check_output', side_effect=error), contextlib.redirect_stderr(output):
            with self.assertRaises(subprocess.CalledProcessError) as caught:
                smoke.docker('run')
        self.assertIs(caught.exception, error)
        self.assertIn('invalid reference format', output.getvalue())
