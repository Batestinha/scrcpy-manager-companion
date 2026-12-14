"""Exercise display metadata/power only; never read or capture secure app content."""
import argparse
import datetime
import json
import os
from pathlib import Path
import re
import socket
import subprocess
import time
import uuid

parser = argparse.ArgumentParser()
parser.add_argument('--serial', required=True)
parser.add_argument('--report', required=True)
args = parser.parse_args()
installed = Path(os.environ['LOCALAPPDATA']) / 'Programs/ScrcpyManager/current'
adb = str(installed / 'deps/scrcpy/adb.exe')
ctl = str(installed / 'scrcpyctl.exe')
report = []
log_path = Path(os.environ['LOCALAPPDATA']) / 'ScrcpyManager/logs/manager.jsonl'

def run(command, timeout=20):
    p = subprocess.run(command, capture_output=True, text=True, encoding='utf-8', errors='replace', timeout=timeout)
    if p.returncode:
        raise RuntimeError(f'Command failed ({p.returncode}): {p.stderr.strip()}')
    return p.stdout

def shell(*command):
    return run([adb, '-s', args.serial, 'shell', *command])

def status():
    port = int(run([adb, '-s', args.serial, 'forward', 'tcp:0', 'localabstract:scrcpy_manager_companion_v1']).strip())
    try:
        with socket.create_connection(('127.0.0.1', port), timeout=5) as peer:
            io = peer.makefile('rwb')
            io.write(f'HELLO 1 {uuid.uuid4()}\n'.encode()); io.flush()
            assert io.readline().strip() == b'HELLO 1'
            io.write(b'DISPLAY_STATUS\n'); io.flush()
            line = io.readline().decode()
            assert line.startswith('DISPLAY_STATUS '), line
            return json.loads(line.split(' ', 1)[1])
    finally:
        run([adb, '-s', args.serial, 'forward', '--remove', f'tcp:{port}'])

def session():
    data = json.loads(run([ctl, 'status', '--json']))
    assert data['ok'], data.get('error')
    return next(s for s in data['data']['sessions'] if s['transport'] == args.serial)

initial = session()
video_pid = initial['processId']

def verify(name, off, secure, intent='managed', seconds=12):
    deadline = time.monotonic() + seconds
    matches = 0
    while time.monotonic() < deadline:
        state = status()
        panel_dump = shell('dumpsys', 'SurfaceFlinger', '--displays')
        physical = re.search(r'connectionType=Internal(?:(?!\n(?:Virtual )?Display ).)*?powerMode=(\w+)', panel_dump, re.S)
        actual_off = physical and physical.group(1).lower() == 'off'
        if (state['intent'] == intent and state['panelOff'] == off and actual_off == off
                and (secure is None or state['secure'] == secure) and state['error'] is None):
            matches += 1
            if matches >= 2:
                live = session()
                assert live['processId'] == video_pid and live['state'] == 'running', live
                item = dict(test=name, passed=True, at=datetime.datetime.now(datetime.timezone.utc).isoformat(),
                            videoPid=video_pid, panelOff=bool(actual_off), policy=state)
                if off and secure is False:
                    with log_path.open('rb') as log:
                        log.seek(max(0, log.seek(0, 2) - 65536))
                        lines = log.read().decode('utf-8', errors='replace').splitlines()[1:]
                    frame_rates = []
                    for line in lines:
                        entry = json.loads(line)
                        data = entry.get('data', {})
                        if entry.get('event') != 'scrcpy.output' or data.get('device') != initial['hardwareSerial'] or data.get('leg') != 'video':
                            continue
                        age = (datetime.datetime.now(datetime.timezone.utc) - datetime.datetime.fromisoformat(entry['timestamp'])).total_seconds()
                        match = re.fullmatch(r'INFO: (\d+) fps', data.get('line', ''))
                        if age < 3 and match:
                            frame_rates.append(int(match.group(1)))
                    if not any(fps > 0 for fps in frame_rates):
                        matches = 0
                        time.sleep(0.5)
                        continue
                    item['recentVideoFps'] = frame_rates
                report.append(item)
                Path(args.report).write_text(json.dumps(report, indent=2))
                print(json.dumps({k: item[k] for k in ('test', 'passed', 'videoPid', 'panelOff')}), flush=True)
                return
        else:
            matches = 0
        time.sleep(0.5)
    report.append(dict(test=name, passed=False, policy=state))
    Path(args.report).write_text(json.dumps(report, indent=2))
    raise AssertionError(f'{name} did not settle: {state}')

def probe(secure=False, surface=False):
    shell('am', 'start', '-W', '-n', 'com.diogobatista.scrcpypolicyprobe/.ProbeActivity',
          '--ez', 'secure', str(secure).lower(), '--ez', 'secureSurface', str(surface).lower())

try:
    probe()
    verify('normal-content', True, False)
    for cycle in range(2):
        probe(True)
        verify(f'secure-window-{cycle + 1}', False, True)
        probe()
        verify(f'secure-window-clear-{cycle + 1}', True, False)
    probe(surface=True)
    verify('secure-surface-without-window-flag', False, True)
    probe()
    verify('secure-surface-clear', True, False)
    probe(True)
    verify('secure-window-before-backgrounding', False, True)
    shell('am', 'start', '-W', '-n', 'com.diogobatista.scrcpypolicyprobe/.NormalActivity')
    verify('secure-window-in-background', True, False)
    probe()
    verify('return-to-normal-window', True, False)
    # Reproduce Android overwriting physical panel power without a manual key event.
    shell('CLASSPATH=/data/local/tmp/scrcpy-displaypower.jar', 'app_process', '/', 'helper.displaypower.DisplayPowerMain', 'on')
    verify('automatic-panel-wake-repaired', True, False)
finally:
    shell('input', 'keyevent', 'KEYCODE_HOME')
