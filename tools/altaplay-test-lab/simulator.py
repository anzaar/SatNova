"""Deterministic model for AltaPlay Receiver HDMI/remote acceptance tests.

This is a test model, not an HDMI driver or a replacement for Vestel testing.
It intentionally has no elapsed-time/session timeout logic.
"""
from dataclasses import dataclass, field

REMOTE_KEYS = {
    "UP", "DOWN", "LEFT", "RIGHT", "OK", "BACK", "MENU",
    "CH+", "CH-", "EPG", "TEXT",
    *{str(n) for n in range(10)},
}
LOCAL_KEYS = {"HOME", "TV_INPUT", "VOLUME_UP", "VOLUME_DOWN", "POWER", "SETTINGS"}


@dataclass
class TestLab:
    selected_hdmi: str = "HDMI 1"
    active_source: str = "HDMI 1"
    accessibility_enabled: bool = True
    zen4_online: bool = True
    received: list[str] = field(default_factory=list)

    @property
    def forwarding_active(self) -> bool:
        return self.accessibility_enabled and self.zen4_online and self.active_source == self.selected_hdmi

    def select_source(self, source: str) -> bool:
        if source not in {"HDMI 1", "HDMI 2", "TV", "APPS"}:
            raise ValueError(f"Unsupported simulated source: {source}")
        self.active_source = source
        return self.forwarding_active

    def press(self, key: str) -> str:
        if key in LOCAL_KEYS:
            return "LOCAL"
        if key not in REMOTE_KEYS:
            raise ValueError(f"Unsupported simulated key: {key}")
        if not self.forwarding_active:
            return "BLOCKED"
        self.received.append(key)
        return "FORWARDED"
