"""Test the real dispatch guard and remote source checks without network calls."""
from pathlib import Path
import re
import subprocess
import sys
from textwrap import dedent
import unittest
from unittest.mock import patch
from urllib.error import HTTPError

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'scripts'))

import release_source as source
import select_release as selector


SHA = 'a' * 40
OTHER = 'b' * 40
VERSION = '1.2.3'
REF = 'refs/tags/' + VERSION
TAG = f'{source.REPOSITORY}/git/ref/tags/{VERSION}'
MAIN = f'{source.REPOSITORY}/compare/{SHA}...main'
WORKFLOW = (ROOT / '.github/workflows/build-release.yml').read_text()


def tag(version=VERSION, revision=SHA, kind='commit'):
    return {'ref': 'refs/tags/' + version, 'object': {'sha': revision, 'type': kind}}


class ReleaseSourceTest(unittest.TestCase):
    def setUp(self):
        self.replies = {TAG: tag(), MAIN: {'status': 'ahead', 'merge_base_commit': {'sha': SHA}}}

        def api(endpoint):
            if endpoint not in self.replies:
                raise HTTPError(endpoint, 404, 'Missing fixture ref', {}, None)
            return self.replies[endpoint]

        self.api = self.enterContext(patch.object(source, 'github_api', side_effect=api))
        self.enterContext(patch.object(source, 'command', return_value=SHA))

    def test_older_commit_advancing_main_multiple_tags_and_repeat_builds(self):
        self.replies[MAIN]['status'] = 'identical'
        source.validate(REF, SHA)
        self.replies[MAIN]['status'] = 'ahead'
        source.validate(REF, SHA)
        other_tag = f'{source.REPOSITORY}/git/ref/tags/1.2.4'
        self.replies[other_tag] = tag(version='1.2.4')
        source.validate('refs/tags/1.2.4', SHA)
        self.assertEqual([TAG, MAIN, TAG, MAIN, other_tag, MAIN],
                         [call.args[0] for call in self.api.call_args_list])

    def test_exact_annotated_tag_peeled_to_event_commit(self):
        annotated = 'c' * 40
        self.replies[TAG] = tag(revision=annotated, kind='tag')
        self.replies[f'{source.REPOSITORY}/git/tags/{annotated}'] = {
            'sha': annotated, 'object': {'sha': SHA, 'type': 'commit'}}
        source.validate(REF, SHA)
        self.replies[f'{source.REPOSITORY}/git/tags/{annotated}']['sha'] = OTHER
        with self.assertRaisesRegex(ValueError, 'Annotated release tag identity'):
            source.validate(REF, SHA)

    def test_moved_or_deleted_tag_rejected_at_publication(self):
        source.validate(REF, SHA)
        self.replies[TAG] = tag(revision=OTHER)
        with self.assertRaisesRegex(ValueError, 'does not point to the selected revision'):
            source.validate(REF, SHA)
        del self.replies[TAG]
        with self.assertRaises(HTTPError) as error:
            source.validate(REF, SHA)
        self.assertEqual(404, error.exception.code)
        error.exception.close()

    def test_wrong_checkout_and_invalid_ref_do_not_query_github(self):
        with self.assertRaisesRegex(ValueError, 'Checked-out commit'):
            source.validate(REF, OTHER)
        for invalid in ('refs/heads/' + VERSION, 'refs/tags/01.2.3', 'refs/tags/1.2.3\n'):
            with self.subTest(ref=invalid), self.assertRaisesRegex(ValueError, 'plain refs/tags'):
                source.validate(invalid, SHA)
        self.api.assert_not_called()

    def test_wrong_ref_from_api_and_noncommit_object_rejected(self):
        for value in (tag(version='1.2.30'), tag(kind='tree')):
            with self.subTest(tag=value), self.assertRaises(ValueError):
                self.replies[TAG] = value
                source.validate(REF, SHA)

    def test_release_requires_commit_on_main_history(self):
        for status, base in (('behind', SHA), ('diverged', OTHER), ('ahead', OTHER)):
            with self.subTest(status=status, base=base), self.assertRaisesRegex(ValueError, 'outside main'):
                self.replies[MAIN] = {'status': status, 'merge_base_commit': {'sha': base}}
                source.validate(REF, SHA)


    def test_optional_version_selects_numeric_latest_and_explicit_old_tag(self):
        latest = '1.2.10'
        self.replies[f'{source.REPOSITORY}/git/ref/tags/{latest}'] = tag(version=latest)
        self.replies[f'{source.REPOSITORY}/tags?per_page=100&page=1'] = [
            {'name': name, 'commit': {'sha': SHA}}
            for name in ('1.2.9', 'v99.0.0', '01.2.3', latest, VERSION)
        ]
        self.assertEqual((latest, SHA), selector.select(''))
        self.assertEqual((VERSION, SHA), selector.select(VERSION))
        self.replies[f'{source.REPOSITORY}/git/ref/tags/{latest}'] = tag(version=latest, revision=OTHER)
        with self.assertRaisesRegex(ValueError, 'changed during selection'):
            selector.select('')
        with self.assertRaisesRegex(ValueError, 'plain X.Y.Z'):
            selector.select('v1.2.3')

    def test_auto_selection_does_not_fall_back_when_latest_is_not_on_main(self):
        latest = '1.2.10'
        self.replies[f'{source.REPOSITORY}/git/ref/tags/{latest}'] = tag(version=latest, revision=OTHER)
        self.replies[f'{source.REPOSITORY}/tags?per_page=100&page=1'] = [
            {'name': latest, 'commit': {'sha': OTHER}},
            {'name': VERSION, 'commit': {'sha': SHA}},
        ]
        self.replies[f'{source.REPOSITORY}/compare/{OTHER}...main'] = {
            'status': 'diverged', 'merge_base_commit': {'sha': SHA}}
        with self.assertRaisesRegex(ValueError, 'outside main history'):
            selector.select('')


class ReleaseWorkflowTest(unittest.TestCase):
    def guard(self, **overrides):
        guard_step = WORKFLOW.split('    steps:\n', 1)[1].split('      - uses: actions/checkout@', 1)[0]
        shell = dedent(guard_step.split('        run: |\n', 1)[1])
        env = {
            'GITHUB_REPOSITORY': source.REPOSITORY, 'GITHUB_EVENT_NAME': 'workflow_dispatch',
            'GITHUB_ACTOR': 'Oleg520', 'GITHUB_TRIGGERING_ACTOR': 'Oleg520', 'GITHUB_REF': 'refs/heads/main',
        } | overrides
        return subprocess.run(['bash', '-euo', 'pipefail', '-c', shell], env=env, capture_output=True, text=True)

    def test_only_literal_main_ref_is_accepted_before_checkout(self):
        good = self.guard()
        self.assertEqual(0, good.returncode, good.stderr)
        for ref in (REF, 'refs/heads/' + VERSION, 'refs/Heads/main',
                    'refs/tags/main', 'refs/heads/main/', 'refs/heads/main\n'):
            with self.subTest(ref=ref):
                self.assertEqual(1, self.guard(GITHUB_REF=ref).returncode)

    def test_only_trusted_dispatch_is_accepted(self):
        for key, value in (
            ('GITHUB_REPOSITORY', source.REPOSITORY.lower()), ('GITHUB_EVENT_NAME', 'push'),
            ('GITHUB_ACTOR', 'oleg520'), ('GITHUB_TRIGGERING_ACTOR', 'someone-else'),
        ):
            with self.subTest(key=key):
                self.assertEqual(1, self.guard(**{key: value}).returncode)

    def test_retired_public_build_stops_before_checkout(self):
        for setting, status in (('enabled', 0), ('disabled', 1), ('unexpected', 2)):
            with self.subTest(setting=setting):
                self.assertEqual(status, self.guard(JCV_PUBLIC_BINARY_BUILD=setting).returncode)

    def test_release_origin_is_fixed_with_empty_test_override(self):
        self.assertIn("workflow_dispatch:\n    inputs:\n      version:", WORKFLOW)
        self.assertIn("type: string\n        required: false", WORKFLOW)
        self.assertNotIn('inputs.api_origin', WORKFLOW)
        self.assertIn('    env:\n      VITE_API_URL: https://visualizer.devport.ru\n    steps:', WORKFLOW)
        self.assertEqual(2, WORKFLOW.count('VITE_API_URL:'))
        self.assertIn("      - name: Build and test frontend\n        working-directory: release-source/frontend\n"
                      "        env:\n          VITE_API_URL: ''\n", WORKFLOW)
        self.assertIn("['origin'](os.environ['VITE_API_URL'])", WORKFLOW)
        self.assertIn('      - name: Build release assets\n        run: |\n', WORKFLOW)
        self.assertIn('python3 scripts/package-release.py', WORKFLOW)

    def test_workflow_binds_version_and_rechecks_before_attempt_specific_uploads(self):
        self.assertIn('run-name: Build release ${{ github.ref }} (tag source v2)\n', WORKFLOW)
        self.assertIn('ref: ${{ github.sha }}\n          path: release-control', WORKFLOW)
        self.assertIn('ref: ${{ steps.release_ref.outputs.sha }}\n          path: release-source', WORKFLOW)
        self.assertIn('-Dgit.tag="refs/tags/$RELEASE_VERSION"', WORKFLOW)
        self.assertEqual(2, WORKFLOW.count('python3 release-control/scripts/select_release.py --check release-source'))
        recheck, uploads = WORKFLOW.split('      - name: Recheck the remote tag before publishing artifacts\n')
        self.assertIn('--jar release-bundle/backend.jar', recheck)
        self.assertIn('--manifest release-bundle/release.json', recheck)
        self.assertIn('run: python3 release-control/scripts/select_release.py --check release-source\n'
                      '      - uses: actions/upload-artifact@', uploads)
        publication = uploads.split('      - name: Clean job-owned', 1)[0]
        self.assertNotIn('if:', publication)
        for name in ('release', 'backend-image'):
            self.assertIn(f'name: {name}-v2-${{{{ steps.release_ref.outputs.version }}}}-'
                          '${{ steps.release_ref.outputs.sha }}-${{ github.run_attempt }}', publication)
        self.assertEqual(2, publication.count('retention-days: 7'))

