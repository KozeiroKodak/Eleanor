"""Host-only reference safety model. No serial/USB access and no actuation.
A future firmware implementation must independently enforce the same contract.
"""
from dataclasses import dataclass

@dataclass(frozen=True)
class Frame:
    session: int
    sequence: int
    command: str
    value: int = 0

class SimulatedEndpoint:
    def __init__(self, timeout_ms=1000):
        if not 100 <= timeout_ms <= 5000:
            raise ValueError("timeout out of bounds")
        self.timeout_ms = timeout_ms
        self.session = None
        self.sequence = -1
        self.last_seen = None
        self.armed = False
        self.position = 0
        self._last_frame = None
        self._last_result = None

    def safe(self):
        self.armed = False
        self.position = 0

    def connect(self, session, now):
        if type(session) is not int or not 1 <= session <= 2**31-1:
            raise ValueError("invalid session")
        self.safe()
        self.session, self.sequence, self.last_seen = session, -1, now
        self._last_frame = self._last_result = None

    def tick(self, now):
        if self.last_seen is None or now < self.last_seen or now-self.last_seen >= self.timeout_ms:
            self.safe()
            self.session = None
            self._last_frame = self._last_result = None

    def disconnect(self):
        self.safe()
        self.session = None
        self.last_seen = None
        self._last_frame = self._last_result = None

    def receive(self, frame, now, authorized=False):
        self.tick(now)
        if self.session is None or frame.session != self.session:
            return "NACK_SESSION"
        if type(frame.sequence) is not int or not 0 <= frame.sequence <= 2**31-1:
            return "NACK_SEQUENCE"
        if frame.command == "STOP" and frame.value == 0:
            self.safe()
            # A STOP is always safe; a stale STOP must not re-arm a device.
            if frame.sequence > self.sequence:
                self.sequence = frame.sequence
                self._last_frame, self._last_result = frame, "ACK_STOP"
            return "ACK_STOP"
        if frame.sequence == self.sequence and frame == self._last_frame:
            return self._last_result
        if frame.sequence <= self.sequence:
            return "NACK_SEQUENCE"
        if frame.command == "PING" and frame.value == 0:
            result = "ACK_PING"
        elif frame.command == "ARM" and frame.value == 0 and authorized:
            self.armed = True
            result = "ACK_ARM"
        elif frame.command == "POSITION" and self.armed and authorized and type(frame.value) is int and -30 <= frame.value <= 30:
            self.position = frame.value
            result = "ACK_POSITION"
        else:
            return "NACK_POLICY"
        self.last_seen, self.sequence = now, frame.sequence
        self._last_frame, self._last_result = frame, result
        return result
