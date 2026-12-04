# Protocolo — referência de segurança

O simulador host-only modela sessões, sequência monotônica, ACK/NACK, autorização explícita, limites de posição ilustrativos, STOP e watchdog. Não é firmware, não abre USB/serial e não controla componentes. Os limites físicos, energia, identificação, checksum e framing deverão ser validados antes de integrar Arduino Leonardo/Uno R3. Testes: python -m unittest discover -s tests -p test_peripheral_protocol.py.
