from __future__ import annotations
import json
import os
from pathlib import Path
import re
import subprocess
import time
from xml.etree import ElementTree

ROOT = Path('/home/makaiqi/projects/EAT')
ADB = ROOT / '.toolchain/android-sdk/platform-tools/adb'
SERIAL = os.environ.get('ANDROID_SERIAL')
if not SERIAL:
    raise SystemExit('ANDROID_SERIAL is required; use only the currently authorized device')
OUT = ROOT / '.verification'
OUT.mkdir(exist_ok=True)
ENV = dict(os.environ, HOME=str(ROOT / '.home'), ANDROID_USER_HOME=str(ROOT / '.android'))
results = []


def adb(*args: str, timeout: int = 30) -> str:
    completed = subprocess.run(
        [str(ADB), '-P', '5038', '-s', SERIAL, *args],
        env=ENV, capture_output=True, text=True, timeout=timeout,
    )
    if completed.returncode:
        raise RuntimeError(f'adb {args[0]} failed: {completed.stdout}{completed.stderr}')
    return completed.stdout


def dump(label: str):
    adb('shell', 'uiautomator', 'dump', '/data/local/tmp/eat-native.xml')
    xml = adb('shell', 'cat', '/data/local/tmp/eat-native.xml')
    (OUT / f'{label}.xml').write_text(xml, encoding='utf-8')
    root = ElementTree.fromstring(xml[xml.find('<?xml'):])
    nodes = []
    for node in root.iter('node'):
        text = node.attrib.get('text') or node.attrib.get('content-desc', '')
        if text:
            nodes.append({'text': text, 'bounds': node.attrib.get('bounds', '')})
    return nodes


def screenshot(label: str):
    data = subprocess.run(
        [str(ADB), '-P', '5038', '-s', SERIAL, 'exec-out', 'screencap', '-p'],
        env=ENV, capture_output=True, timeout=30,
    )
    if data.returncode == 0:
        (OUT / f'{label}.png').write_bytes(data.stdout)


def assert_text(nodes, expected: str, present: bool = True):
    found = any(node['text'] == expected for node in nodes)
    if found != present:
        raise AssertionError(f'expected {expected!r} present={present}; visible={[n["text"] for n in nodes]}')


def click(nodes, text: str):
    matches = [node for node in nodes if node['text'] == text]
    if not matches:
        raise AssertionError(f'click target {text!r} not found; visible={[n["text"] for n in nodes]}')
    bounds = matches[-1]['bounds']
    numbers = [int(value) for value in re.findall(r'\d+', bounds)]
    x1, y1, x2, y2 = numbers
    x, y = (x1 + x2) // 2, (y1 + y2) // 2
    adb('shell', 'input', 'tap', str(x), str(y))
    time.sleep(1.2)


def step(label: str, target: str, expected: str, screenshot_too: bool = False):
    before = dump(f'before-{label}')
    click(before, target)
    after = dump(label)
    assert_text(after, expected)
    results.append({'step': label, 'action': f'click {target}', 'assert': expected, 'status': 'PASS'})
    if screenshot_too:
        screenshot(label)


adb('shell', 'am', 'force-stop', 'com.mashangkaifan.eat')
adb('shell', 'am', 'start', '-W', '-n', 'com.mashangkaifan.eat/.MainActivity')
time.sleep(2)
home = dump('home')
assert_text(home, '马上开饭')
assert_text(home, '今天吃点好的')
results.append({'step': 'home', 'action': 'launch', 'assert': '首页与菜谱列表', 'status': 'PASS'})
screenshot('home')
step('orders', '订单', '厨房订单', True)
step('discover', '发现', '探索发现', True)
step('messages', '消息', '全部已读', True)
step('profile', '我的', '我的厨房', True)
step('home-again', '菜谱', '马上开饭')
step('added', '增加一份', '菜篮里有 1 份菜')
time.sleep(4.5)  # 等待 Snackbar 消失，避免遮挡菜篮按钮
step('cart', '去下单', '我的菜篮', True)
step('order-complete', '提交订单', 'ORD-1002', True)
step('home-cleared', '菜谱', '马上开饭')
home_after = dump('home-cleared-check')
assert_text(home_after, '去下单', present=False)
results.append({'step': 'cart-cleared', 'action': 'verify', 'assert': '菜篮悬浮条不存在', 'status': 'PASS'})
adb('shell', 'rm', '/data/local/tmp/eat-native.xml')
(OUT / 'native-flow-results.json').write_text(json.dumps(results, ensure_ascii=False, indent=2), encoding='utf-8')
print(json.dumps({'status': 'PASS', 'steps': len(results), 'results': results}, ensure_ascii=False, indent=2))
