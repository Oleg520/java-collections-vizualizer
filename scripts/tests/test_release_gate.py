"""Offline release eligibility fixtures: no real tags or GitHub writes."""
import os
from pathlib import Path
import sys
import unittest
from urllib.error import HTTPError
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import release_gate as gate

REPO = 'Oleg520/java-collections-vizualizer'
SHA = 'a' * 40
OWNER = {'login': 'Oleg520'}


def run(number=1, workflow=gate.VERIFY, **changes):
    return {'id': number, 'run_number': number, 'run_attempt': 1,
            'head_sha': SHA, 'head_branch': 'main', 'event': 'workflow_dispatch',
            'repository': {'full_name': REPO}, 'head_repository': {'full_name': REPO},
            'path': f'.github/workflows/{workflow}', 'actor': OWNER,
            'triggering_actor': OWNER, 'status': 'completed', 'conclusion': 'success',
            **changes}


class ReleaseGateTest(unittest.TestCase):
    def validate(self, verifies, builds=(), tags='1.2.3', ref='refs/heads/main',
                 main=SHA, version='1.2.3'):
        with (patch.object(gate, 'current_main', return_value=main),
              patch.object(gate, 'command', return_value=tags),
              patch.object(gate, 'workflow_runs', side_effect=[verifies, builds]),
              patch.object(gate, 'require_remote_tag') as remote):
            gate.validate(REPO, ref, SHA, version)
            remote.assert_called_once_with(REPO, SHA, version)

    def test_exact_main_unique_tag_latest_success_and_no_previous_build(self):
        self.validate([run(1, conclusion='failure'), run(2)])

    def test_bad_ref_main_version_or_tags(self):
        for kwargs in ({'ref': 'refs/heads/feature'}, {'main': 'b' * 40},
                       {'version': '01.2.3'}, {'tags': ''},
                       {'tags': '1.2.3\n1.2.4'}):
            with self.subTest(kwargs=kwargs), self.assertRaises(ValueError):
                self.validate([run()], **kwargs)

    def test_missing_failed_pending_or_non_owner_latest_verify(self):
        for runs in ([], [run(), run(2, conclusion='failure')],
                     [run(), run(2, status='in_progress', conclusion=None)],
                     [run(), run(2, actor={'login': 'other'})],
                     [run(), run(2, triggering_actor={'login': 'other'})]):
            with self.subTest(runs=runs), self.assertRaises(ValueError):
                self.validate(runs)

    def test_existing_success_and_hidden_prior_success_block(self):
        with self.assertRaises(ValueError):
            self.validate([run()], [run(2, gate.BUILD)])
        previous = run(2, gate.BUILD)
        latest = run(2, gate.BUILD, run_attempt=2, conclusion='failure')
        with patch.object(gate, 'github_api', return_value=previous), self.assertRaises(ValueError):
            self.validate([run()], [latest])

    def test_main_change_after_checks_blocks(self):
        with (patch.object(gate, 'current_main', side_effect=[SHA, 'b' * 40]),
              patch.object(gate, 'command', return_value='1.2.3'),
              patch.object(gate, 'workflow_runs', side_effect=[[run()], []]),
              patch.object(gate, 'require_remote_tag'),
              self.assertRaises(ValueError)):
            gate.validate(REPO, 'refs/heads/main', SHA, '1.2.3')

    def test_remote_tag_accepts_lightweight_and_annotated_commit(self):
        ref_path = f'{REPO}/git/ref/tags/1.2.3'
        list_path = f'{REPO}/tags?per_page=100&page=1'
        for annotated in (False, True):
            with self.subTest(annotated=annotated):
                obj = {'type': 'tag', 'sha': 'c' * 40} if annotated else {'type': 'commit', 'sha': SHA}
                responses = {
                    ref_path: {'ref': 'refs/tags/1.2.3', 'object': obj},
                    list_path: [
                        {'name': '1.2.3', 'commit': {'sha': SHA}},
                        {'name': 'nightly', 'commit': {'sha': SHA}},
                        {'name': '1.2.2', 'commit': {'sha': 'b' * 40}},
                    ],
                    f'{REPO}/git/tags/' + 'c' * 40: {'object': {'type': 'commit', 'sha': SHA}},
                }
                with patch.object(gate, 'github_api', side_effect=responses.__getitem__) as api:
                    gate.require_remote_tag(REPO, SHA, '1.2.3')
                    self.assertEqual(2, sum(call.args == (ref_path,) for call in api.call_args_list))

    def test_remote_tag_rejects_deleted_retargeted_or_ambiguous_ref(self):
        ref = {'ref': 'refs/tags/1.2.3', 'object': {'type': 'commit', 'sha': SHA}}
        moved = {'ref': 'refs/tags/1.2.3', 'object': {'type': 'commit', 'sha': 'b' * 40}}
        tags = [{'name': '1.2.3', 'commit': {'sha': SHA}}]
        missing = HTTPError('https://api.github.com', 404, 'Not Found', {}, None)
        cases = [
            ([missing], HTTPError),
            ([moved], ValueError),
            ([ref, []], ValueError),
            ([ref, tags + [{'name': '1.2.4', 'commit': {'sha': SHA}}]], ValueError),
            ([ref, tags, moved], ValueError),
            ([ref, tags + tags], ValueError),
            ([ref, tags, missing], HTTPError),
        ]
        for responses, error in cases:
            with self.subTest(responses=responses):
                with patch.object(gate, 'github_api', side_effect=responses):
                    with self.assertRaises(error):
                        gate.require_remote_tag(REPO, SHA, '1.2.3')

    def test_remote_inventory_checks_later_pages_and_fails_at_bound(self):
        ref = {'ref': 'refs/tags/1.2.3', 'object': {'type': 'commit', 'sha': SHA}}
        page = [{'name': f'other-{i}', 'commit': {'sha': SHA}} for i in range(100)]
        selected = [{'name': '1.2.3', 'commit': {'sha': SHA}}]
        with patch.object(gate, 'github_api', side_effect=[ref, page, selected, ref]):
            gate.require_remote_tag(REPO, SHA, '1.2.3')
        with patch.object(gate, 'github_api', side_effect=[ref, page, selected + [
                {'name': '1.2.4', 'commit': {'sha': SHA}}]]):
            with self.assertRaisesRegex(ValueError, 'exactly one remote'):
                gate.require_remote_tag(REPO, SHA, '1.2.3')
        with (patch.object(gate, 'MAX_TAG_PAGES', 1),
              patch.object(gate, 'github_api', side_effect=[ref, page]),
              self.assertRaisesRegex(ValueError, 'bound exceeded')):
            gate.require_remote_tag(REPO, SHA, '1.2.3')

    def test_second_gate_rejects_remote_tag_change_with_unchanged_local_checkout(self):
        ref = {'ref': 'refs/tags/1.2.3', 'object': {'type': 'commit', 'sha': SHA}}
        moved = {'ref': 'refs/tags/1.2.3', 'object': {'type': 'commit', 'sha': 'b' * 40}}
        tags = [{'name': '1.2.3', 'commit': {'sha': SHA}}]
        with (patch.object(gate, 'current_main', return_value=SHA),
              patch.object(gate, 'command', return_value='1.2.3'),
              patch.object(gate, 'workflow_runs', side_effect=[[run()], [], [run()], []]),
              patch.object(gate, 'github_api', side_effect=[ref, tags, ref, moved])):
            gate.validate(REPO, 'refs/heads/main', SHA, '1.2.3')
            with self.assertRaisesRegex(ValueError, 'Remote release tag'):
                gate.validate(REPO, 'refs/heads/main', SHA, '1.2.3')

    def test_run_inventory_rejects_wrong_identity_and_missing_rows(self):
        for rows, total in (([run(head_sha='b' * 40)], 1),
                            ([run(head_repository={'full_name': 'fork/repo'})], 1),
                            ([run(event='pull_request')], 1),
                            ([run(path='.github/workflows/other.yml')], 1),
                            ([], 1), ([run(), run()], 2), ([], 1000)):
            with (self.subTest(rows=rows, total=total),
                  patch.object(gate, 'github_api', return_value={
                      'total_count': total, 'workflow_runs': rows}),
                  self.assertRaises(ValueError)):
                gate.workflow_runs(REPO, SHA, gate.VERIFY)

    def test_non_owner_and_non_manual_entrypoint_fail_before_git(self):
        env = {'GITHUB_REPOSITORY': REPO, 'GITHUB_ACTOR': 'Oleg520',
               'GITHUB_TRIGGERING_ACTOR': 'Oleg520', 'GITHUB_EVENT_NAME': 'workflow_dispatch'}
        for changes in ({'GITHUB_ACTOR': 'other'}, {'GITHUB_TRIGGERING_ACTOR': 'other'},
                        {'GITHUB_EVENT_NAME': 'pull_request'}, {'GITHUB_REPOSITORY': 'fork/repo'}):
            with (patch.dict(os.environ, env | changes, clear=True),
                  patch.object(gate, 'command') as command, self.assertRaises(SystemExit)):
                gate.main()
                command.assert_not_called()


if __name__ == '__main__':
    unittest.main()
