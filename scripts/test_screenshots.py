import unittest
from unittest.mock import call, patch

from screenshots import PACKAGE, TABS, select_tab


def hierarchy(label, *, selected=False, nested=True, package=PACKAGE):
    state = 'selected="true" clickable="false"' if selected else 'selected="false" clickable="true"'
    name = f'content-desc="{label}"'
    child = f'<node package="{package}" {name} clickable="false"/>' if nested else ''
    return (f'<hierarchy><node package="{package}" text="{label}"/>'
            f'<node package="{package}" bounds="[652,2140][840,2320]" {state} '
            f'{"" if nested else name}>{child}</node></hierarchy>').encode()


@patch('screenshots.time.sleep')
@patch('screenshots.log')
@patch('screenshots.shell')
class SelectTabTest(unittest.TestCase):
    def test_tap_parent_and_confirm_selected_in_all_languages(self, shell, log, sleep):
        for _, labels in TABS:
            for label in labels:
                with self.subTest(label=label):
                    shell.reset_mock()
                    shell.side_effect = [None, hierarchy(label), None, None, hierarchy(label, selected=True)]
                    select_tab(labels)
                    self.assertEqual(shell.call_args_list[2], call('input tap 746 2230'))
                    log.assert_called_with('Selected tab: ' + label)

    def test_selected_tab_can_have_a_direct_name_and_no_click_action(self, shell, log, sleep):
        shell.side_effect = [None, b'<truncated', None, hierarchy('Home', selected=True, nested=False)]
        select_tab(('Home',))
        self.assertEqual(shell.call_count, 4)
        log.assert_called_once_with('Selected tab: Home')

    def test_wrong_screen_or_package_cannot_confirm_selection(self, shell, log, sleep):
        for xml in (hierarchy('Home', selected=True), hierarchy('Subjects', package='other', selected=True)):
            shell.return_value = xml
            with self.assertRaisesRegex(RuntimeError, 'Tab selection not confirmed'):
                select_tab(('Subjects',))
        self.assertFalse(any(c.args[0].startswith('input tap') for c in shell.call_args_list))
        log.assert_not_called()

    def test_missed_tap_is_not_a_success(self, shell, log, sleep):
        shell.return_value = hierarchy('Subjects')
        with self.assertRaisesRegex(RuntimeError, 'Tab selection not confirmed'):
            select_tab(('Subjects',))
        log.assert_not_called()
