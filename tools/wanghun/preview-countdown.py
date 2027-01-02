"""生成仅供试听的原创召唤倒计时；不会写入游戏资源或注册音效。"""
from pathlib import Path
import json
import subprocess
import wave
import numpy as np

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'out/wanghun-audio-preview'
FFMPEG = Path('C:/Program Files/ffmpeg/bin/ffmpeg.exe')
REFERENCE = ROOT / 'src/main/resources/assets/noellesroles/sounds/wanghun/music/trial.ogg'
SR = 44100
DURATION = 30
BEAT = .6  # 与本地审判曲的 100 BPM 对齐，细分节奏逐段加密。
OUT.mkdir(parents=True, exist_ok=True)
rng = np.random.default_rng(20270102)
mix = np.zeros((SR * 32, 2), dtype=np.float64)


def freq(note):
    return 440 * 2 ** ((note - 69) / 12)


def add(signal, at, gain=1, pan=0):
    start = round(at * SR)
    end = min(start + len(signal), len(mix))
    if end <= start:
        return
    signal = signal[:end-start] * gain
    mix[start:end, 0] += signal * np.sqrt((1-pan) / 2)
    mix[start:end, 1] += signal * np.sqrt((1+pan) / 2)


def bell(note, at, gain=.05, pan=0, short=False):
    t = np.arange(round(SR * (.48 if short else .86))) / SR
    f = freq(note)
    # 圆润的音符盒/红石钟琴音色，避免用尖锐锯齿波模拟紧张感。
    voice = (np.sin(2*np.pi*f*t) * np.exp(-t/(.11 if short else .22))
             + .34*np.sin(2*np.pi*f*2*t) * np.exp(-t/.09)
             + .12*np.sin(2*np.pi*f*4.005*t) * np.exp(-t/.035))
    voice *= np.minimum(t/.003, 1)
    add(voice, at, gain, pan)
    add(voice, at+.15, gain*.15, -pan)
    add(voice, at+.3, gain*.065, pan)


def bass(note, at, duration=.28, gain=.065):
    t = np.arange(round(SR*duration)) / SR
    f = freq(note)
    envelope = np.minimum(t/.008, 1) * np.exp(-t/.20) * np.minimum((duration-t)/.025, 1)
    voice = (np.sin(2*np.pi*f*t) + .25*np.sin(4*np.pi*f*t) + .09*np.sin(6*np.pi*f*t)) * envelope
    add(voice, at, gain)


def pad(notes, at, duration, gain):
    t = np.arange(round(SR*duration)) / SR
    envelope = np.minimum(t/.13, 1) * np.minimum((duration-t)/.35, 1)
    voice = sum((np.sin(2*np.pi*freq(n)*t) + .13*np.sin(2*np.pi*freq(n)*2.003*t))
                for n in notes) / len(notes)
    add(voice*envelope*(.9+.1*np.sin(2*np.pi*.7*t)), at, gain, -.12)


def kick(at, gain=.07):
    t = np.arange(round(SR*.3)) / SR
    phase = 2*np.pi*(46*t + 6.4*(1-np.exp(-t*26)))
    add(np.sin(phase)*np.exp(-t*19)*np.minimum(t/.0015, 1), at, gain)


def tick(at, gain=.012, pan=0, snare=False):
    duration = .14 if snare else .044
    t = np.arange(round(SR*duration)) / SR
    noise = rng.standard_normal(len(t))
    noise = (noise - np.roll(noise, 1))*.35
    tone = np.sin(2*np.pi*(186 if snare else 1710)*t)
    voice = (noise*.7 + tone*.3)*np.exp(-t*(36 if snare else 120))
    add(voice*np.minimum(t/.001, 1), at, gain, pan)


def chain(at, gain=.04):
    t = np.arange(round(SR*.85)) / SR
    voice = sum(np.sin(2*np.pi*f*t)*np.exp(-t*(7+i*4))
                for i, f in enumerate([554.37, 1108.73, 1561.2, 2370.4, 3184.8])) / 4
    add(voice*np.minimum(t/.001, 1), at, gain, .2)


# 两拍开场 + 十二个四拍小节 = 正好 30 秒。全新乐句以 F# 为中心。
chain(0, .045)
bass(30, 0, .9, .09)
bell(66, .3, .044, -.15)
bell(73, .9, .037, .15)
chords = [([66, 69, 72, 76], 42), ([67, 70, 73, 76], 43),
          ([64, 67, 71, 74], 40), ([65, 68, 71, 73], 37)]
for bar in range(12):
    at = 1.2 + bar*4*BEAT
    section = bar//4
    notes, root = chords[bar % 4]
    pad([root+12, *notes[:3]], at, 2.55, .018+.006*section)
    order = [0, 2, 1, 3, 2, 1, 3, 2] if section != 1 else [0, 1, 2, 1, 3, 2, 1, 2]
    for step, index in enumerate(order):
        when = at+step*BEAT/2
        bell(notes[index], when, (.05+.008*section)*(1 if step % 2 == 0 else .76),
             -.25 if step % 2 == 0 else .25, section > 0)
        if section > 0 and step % 2 == 1 and bar != 11:
            bell(notes[(index+1) % 4], when+BEAT/4, .022+.008*section, -.12, True)
    for beat in range(4):
        when = at+beat*BEAT
        kick(when, .064+.006*section)
        bass(root if beat % 2 == 0 else root+12, when, .29, .064+.006*section)
        tick(when+BEAT/2, .012+.003*section, .2 if beat % 2 else -.2)
        if beat % 2:
            tick(when, .026+.004*section, -.08, True)
        if section == 2 and bar < 11:
            for subdivision in [1, 3]:
                tick(when+subdivision*BEAT/4, .008, -.3 if subdivision == 1 else .3)
    if bar in [0, 4, 8]:
        chain(at, .034)

# 最后三小节的钟琴叠句与短鼓滚奏，不使用变调加速，保持与审判原曲的节拍关系。
for k in range(16):
    when = 25.2+k*.15
    bell([78, 81, 84, 88, 84, 81, 78, 76][k % 8], when, .021, .18*np.sin(k), True)
for k in range(8):
    tick(27.0+k*.075, .011+.001*k, -.15 if k % 2 else .15, True)

# C# 属和声收束到 F#；最后一拍收掉鼓和高频，把下一个重拍留给审判曲。
envelope = np.interp(np.arange(len(mix))/SR,
                     [0, .04, 10.8, 20.4, 27.6, 28.2, 29.4, 29.96, 30, 32],
                     [0, .8, .9, 1, 1, .78, .46, .24, 0, 0])
mix *= envelope[:, None]
room = mix.copy()
for delay, gain in [(.037, .11), (.079, .075), (.127, .045)]:
    offset = round(delay*SR)
    room[offset:] += mix[:-offset, ::-1]*gain
solo = np.tanh(room[:SR*DURATION]*3.6)*.85
solo[-round(.012*SR):] *= np.linspace(1, 0, round(.012*SR))[:, None]

raw = subprocess.check_output([str(FFMPEG), '-v', 'error', '-i', str(REFERENCE),
                               '-f', 'f32le', '-ar', str(SR), '-ac', '2', '-'])
reference = np.frombuffer(raw, dtype='<f4').reshape(-1, 2)
joined = np.concatenate([solo, reference[:SR*12].copy()])
joined[-round(.35*SR):] *= np.linspace(1, 0, round(.35*SR))[:, None]


def write(name, data):
    assert np.isfinite(data).all() and np.max(np.abs(data)) < .97
    path = OUT / (name+'.wav')
    with wave.open(str(path), 'wb') as output:
        output.setnchannels(2)
        output.setsampwidth(2)
        output.setframerate(SR)
        output.writeframes((data*32767).astype('<i2').tobytes())
    subprocess.run([str(FFMPEG), '-y', '-v', 'error', '-i', str(path), '-codec:a', 'libmp3lame',
                    '-q:a', '2', str(OUT/(name+'.mp3'))], check=True)


write('hell-calling-countdown-v1', solo)
write('countdown-into-trial-preview-v1', joined)
report = dict(status='PREVIEW_ONLY_NOT_IN_GAME', countdown_seconds=30, transition_at_seconds=30,
              joined_preview_seconds=42, sample_rate=SR, bpm=100, seed=20270102,
              peak=float(np.max(np.abs(solo))), rms=float(np.sqrt(np.mean(solo**2))),
              transition_peak_step=float(np.max(np.abs(joined[SR*30]-joined[SR*30-1]))),
              reference=str(REFERENCE.relative_to(ROOT)),
              note='原创程序编曲；衔接试听的第 30 秒后为项目现有本地审判曲的前 12 秒。')
(OUT/'preview-info.json').write_text(json.dumps(report, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')
print(json.dumps(report, ensure_ascii=False, indent=2))
