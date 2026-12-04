import unittest

from simulator import TestLab


class TestLabAcceptanceTests(unittest.TestCase):
    def setUp(self):
        self.lab = TestLab()

    def test_selected_hdmi_forwards_remote_keys(self):
        for key in ("UP", "DOWN", "LEFT", "RIGHT", "OK", "MENU", "BACK", "TEXT", "EPG", "CH+", "CH-", "0", "9"):
            with self.subTest(key=key):
                self.assertEqual(self.lab.press(key), "FORWARDED")

    def test_other_hdmi_blocks_forwarding(self):
        self.lab.select_source("HDMI 2")
        self.assertEqual(self.lab.press("OK"), "BLOCKED")

    def test_tv_and_apps_block_forwarding(self):
        for source in ("TV", "APPS"):
            with self.subTest(source=source):
                self.lab.select_source(source)
                self.assertEqual(self.lab.press("OK"), "BLOCKED")

    def test_return_to_selected_hdmi_restores_forwarding(self):
        self.lab.select_source("TV")
        self.assertEqual(self.lab.press("OK"), "BLOCKED")
        self.lab.select_source("HDMI 1")
        self.assertEqual(self.lab.press("OK"), "FORWARDED")

    def test_no_elapsed_time_or_session_timeout_exists(self):
        self.assertTrue(self.lab.forwarding_active)
        # The model has no clock/timer. Repeated interaction remains enabled.
        for _ in range(10000):
            self.assertEqual(self.lab.press("OK"), "FORWARDED")

    def test_disabled_accessibility_blocks_forwarding(self):
        self.lab.accessibility_enabled = False
        self.assertEqual(self.lab.press("OK"), "BLOCKED")

    def test_offline_receiver_blocks_forwarding(self):
        self.lab.zen4_online = False
        self.assertEqual(self.lab.press("OK"), "BLOCKED")

    def test_tv_local_keys_are_never_forwarded(self):
        for key in ("HOME", "TV_INPUT", "VOLUME_UP", "VOLUME_DOWN", "POWER", "SETTINGS"):
            with self.subTest(key=key):
                self.assertEqual(self.lab.press(key), "LOCAL")
        self.assertEqual(self.lab.received, [])


if __name__ == "__main__":
    unittest.main(verbosity=2)
