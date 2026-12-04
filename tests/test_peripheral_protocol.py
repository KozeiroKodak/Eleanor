import importlib.util
import sys
import unittest
from pathlib import Path

path=Path(__file__).resolve().parents[1]/"hardware/protocol/simulator.py"
spec=importlib.util.spec_from_file_location("eleonor_hardware_sim",path)
module=importlib.util.module_from_spec(spec)
sys.modules[spec.name]=module
spec.loader.exec_module(module)
Frame, SimulatedEndpoint=module.Frame,module.SimulatedEndpoint

class PeripheralProtocolTests(unittest.TestCase):
    def setUp(self):
        self.sim=SimulatedEndpoint()
        self.sim.connect(7,0)
    def test_authorization_and_limits(self):
        self.assertEqual(self.sim.receive(Frame(7,0,"POSITION",10),10,True),"NACK_POLICY")
        self.assertEqual(self.sim.receive(Frame(7,0,"ARM"),20),"NACK_POLICY")
        self.assertEqual(self.sim.receive(Frame(7,0,"ARM"),30,True),"ACK_ARM")
        self.assertEqual(self.sim.receive(Frame(7,1,"POSITION",31),40,True),"NACK_POLICY")
        self.assertEqual(self.sim.receive(Frame(7,1,"POSITION",20),50,True),"ACK_POSITION")
        self.assertEqual(self.sim.position,20)
    def test_watchdog_and_replay(self):
        self.sim.receive(Frame(7,0,"ARM"),10,True)
        self.sim.receive(Frame(7,1,"POSITION",10),20,True)
        self.assertEqual(self.sim.receive(Frame(7,1,"POSITION",11),30,True),"NACK_SEQUENCE")
        self.assertEqual(self.sim.receive(Frame(7,1,"POSITION",10),990,True),"ACK_POSITION")
        self.sim.tick(1020)
        self.assertEqual(self.sim.position,0)
        self.assertFalse(self.sim.armed)
        self.assertEqual(self.sim.receive(Frame(7,2,"ARM"),1021,True),"NACK_SESSION")
    def test_stop_disconnect_and_new_session(self):
        self.sim.receive(Frame(7,0,"ARM"),10,True)
        self.sim.receive(Frame(7,1,"POSITION",10),20,True)
        self.assertEqual(self.sim.receive(Frame(7,0,"STOP"),30),"ACK_STOP")
        self.assertFalse(self.sim.armed)
        self.sim.disconnect()
        self.sim.connect(8,40)
        self.assertEqual(self.sim.receive(Frame(7,2,"ARM"),50,True),"NACK_SESSION")
        self.assertFalse(self.sim.armed)
