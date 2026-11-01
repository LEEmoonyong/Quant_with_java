"""
TA-Lib C 캔들패턴 -> 자바 소스 변환기 (1회성 도구, 기록용).

패턴 61종은 조건식만 다르고 골격이 같다. 손으로 옮기면 어딘가 반드시 틀리므로
C 소스에서 기계적으로 옮겼다. 결과는 TaCandle.java 이고 TaLibParityTest 가 전수 검증한다.

>>> 주의 <<<
이 스크립트를 다시 돌려서 TaCandle.java 를 덮어쓰면 안 된다.
CDLHIKKAKE / CDLHIKKAKEMOD 두 개는 생성 후 손으로 고쳤다. C 원본에 출력 루프 앞
'워밍업 루프'가 따로 있는데 이 변환기는 그 부분을 옮기지 못한다. 덮어쓰면 그 수정이 날아간다.

TA-Lib 을 새 버전으로 올려 패턴을 다시 옮겨야 할 때만,
아래 순서로 쓰고 두 패턴은 다시 손으로 확인할 것.

  1. TA-Lib C 소스를 받아 clean/ 에 주석 정리본을 만든다
  2. python tools/talib/port_patterns.py   → generated_patterns.java
  3. TaCandle.java 의 패턴 부분과 비교해 반영
  4. ./mvnw -o test -Dtest=TaLibParityTest
"""
import glob
import os
import re

SETTING_JAVA = {
    'BodyLong': 'BODY_LONG', 'BodyVeryLong': 'BODY_VERY_LONG', 'BodyShort': 'BODY_SHORT',
    'BodyDoji': 'BODY_DOJI', 'ShadowLong': 'SHADOW_LONG', 'ShadowVeryLong': 'SHADOW_VERY_LONG',
    'ShadowShort': 'SHADOW_SHORT', 'ShadowVeryShort': 'SHADOW_VERY_SHORT',
    'Near': 'NEAR', 'Far': 'FAR', 'Equal': 'EQUAL',
}
SETTING_VAR = {
    'BodyLong': 'bodyLong', 'BodyVeryLong': 'bodyVeryLong', 'BodyShort': 'bodyShort',
    'BodyDoji': 'bodyDoji', 'ShadowLong': 'shadowLong', 'ShadowVeryLong': 'shadowVeryLong',
    'ShadowShort': 'shadowShort', 'ShadowVeryShort': 'shadowVeryShort',
    'Near': 'near', 'Far': 'far', 'Equal': 'equal',
}

PENETRATION = {'CDLABANDONEDBABY', 'CDLDARKCLOUDCOVER', 'CDLEVENINGDOJISTAR', 'CDLEVENINGSTAR',
               'CDLMATHOLD', 'CDLMORNINGDOJISTAR', 'CDLMORNINGSTAR'}

EXTRA_LOCALS = {
    'CDLHIKKAKE': ['int patternIdx = 0;', 'int patternResult = 0;'],
    'CDLHIKKAKEMOD': ['int patternIdx = 0;', 'int patternResult = 0;'],
}


def read(name):
    return open('clean/ta_%s.c' % name, encoding='utf-8', errors='replace').read()


def strip_comments(s):
    s = re.sub(r'/\*.*?\*/', '', s, flags=re.S)
    return re.sub(r'//[^\n]*', '', s)


def parse_totals(init):
    shift = {}
    for m in re.finditer(
            r'(\w+)TrailingIdx\s*=\s*startIdx\s*(?:-\s*(\d+))?\s*-\s*TA_CANDLEAVGPERIOD\((\w+)\)', init):
        shift[m.group(3)] = int(m.group(2) or 0)

    totals = {}
    for m in re.finditer(
            r'(\w+PeriodTotal\d*(?:\[\d+\])?)\s*\+=\s*TA_CANDLERANGE\(\s*(\w+)\s*,\s*i\s*([+-]\s*\d+)?\s*\)', init):
        var, setting = m.group(1), m.group(2)
        off = -int((m.group(3) or '0').replace(' ', ''))
        if var not in totals:
            totals[var] = (setting, shift.get(setting, 0) + off)
    return totals


def java_var(cvar, setting, used):
    m = re.search(r'\[(\d+)\]$', cvar) or re.search(r'PeriodTotal(\d+)$', cvar)
    name = SETTING_VAR[setting] + (m.group(1) if m else '')
    while name in used and used[name] != cvar:
        name += '_'
    used[name] = cvar
    return name


EXPR_RULES = [
    (r'TA_CANDLECOLOR\(', 'color('),
    (r'TA_REALBODYGAPUP\(', 'realBodyGapUp('),
    (r'TA_REALBODYGAPDOWN\(', 'realBodyGapDown('),
    (r'TA_CANDLEGAPUP\(', 'candleGapUp('),
    (r'TA_CANDLEGAPDOWN\(', 'candleGapDown('),
    (r'TA_REALBODY\(', 'realBody('),
    (r'TA_UPPERSHADOW\(', 'upperShadow('),
    (r'TA_LOWERSHADOW\(', 'lowerShadow('),
    (r'TA_HIGHLOWRANGE\(', 'hlRange('),
    (r'\binOpen\b', 'open'),
    (r'\binHigh\b', 'high'),
    (r'\binLow\b', 'low'),
    (r'\binClose\b', 'close'),
    (r'\bstd_fabs\(', 'Math.abs('),
    (r'\bmin\(', 'Math.min('),
    (r'\bmax\(', 'Math.max('),
    (r'\boptInPenetration\b', 'penetration'),
]


def translate(e, varmap):
    def avg_sub(m):
        return '%s.avg(%s)' % (varmap[m.group(2).strip()], m.group(3).strip())

    e = re.sub(r'TA_CANDLEAVERAGE\(\s*(\w+)\s*,\s*([\w\[\]]+)\s*,\s*([^)]+?)\s*\)', avg_sub, e)
    for pat, rep in EXPR_RULES:
        e = re.sub(pat, rep, e)
    return e


def loop_body(name, varmap):
    t = strip_comments(read(name))
    i = t.find('outIdx = 0;')
    j = t.find('} while( i <= endIdx );')
    body = t[i + len('outIdx = 0;'):j]

    body = re.sub(r'for\s*\(\s*totIdx[^;]*;[^;]*;[^)]*\)\s*\{[^{}]*\}', '', body, flags=re.S)
    body = re.sub(r'for\s*\(\s*totIdx[^;]*;[^;]*;[^)]*\)\s*[^;]*;', '', body, flags=re.S)
    body = re.sub(r'\w+PeriodTotal\d*(\[\w+\])?\s*\+=[^;]*;', '', body, flags=re.S)
    body = re.sub(r'^[ \t]*(i|outIdx|\w+TrailingIdx)\+\+[ \t]*;[ \t]*$', '', body, flags=re.M)

    body = re.sub(r'outInteger\[outIdx\+\+\]\s*=', 'out[i] =', body)
    body = re.sub(r'outInteger\[outIdx\]\s*=', 'out[i] =', body)
    return translate(body, varmap)


def tokenize(src):
    toks, i, n = [], 0, len(src)
    while i < n:
        ch = src[i]
        if ch.isspace():
            i += 1
            continue
        if src.startswith('if', i) and not (src[i + 2].isalnum() or src[i + 2] == '_'):
            j = src.index('(', i)
            d, k = 0, j
            while True:
                if src[k] == '(':
                    d += 1
                elif src[k] == ')':
                    d -= 1
                if d == 0:
                    break
                k += 1
            toks.append(('if', src[j + 1:k]))
            i = k + 1
            continue
        if src.startswith('else', i) and not (src[i + 4].isalnum() or src[i + 4] == '_'):
            toks.append(('else', ''))
            i += 4
            continue
        if ch in '{}':
            toks.append((ch, ''))
            i += 1
            continue
        j = src.index(';', i)
        toks.append(('stmt', ' '.join(src[i:j].split())))
        i = j + 1
    return toks


def fmt_cond(cond, ind):
    parts = [ln.strip() for ln in cond.split('\n') if ln.strip()]
    return ('\n' + ind + '        ').join(parts)


def emit_stmt(toks, p, ind, out):
    kind, val = toks[p]
    if kind == '{':
        p += 1
        while toks[p][0] != '}':
            p = emit_stmt(toks, p, ind, out)
        return p + 1
    if kind == 'stmt':
        out.append(ind + val + ';')
        return p + 1
    if kind == 'if':
        out.append(ind + 'if (' + fmt_cond(val, ind) + ') {')
        p = emit_stmt(toks, p + 1, ind + '    ', out)
        if p < len(toks) and toks[p][0] == 'else':
            nxt = p + 1
            if nxt < len(toks) and toks[nxt][0] == 'if':
                inner = []
                end = emit_stmt(toks, nxt, ind, inner)
                inner[0] = ind + '} else ' + inner[0].lstrip()
                out.extend(inner)
                return end
            out.append(ind + '} else {')
            p = emit_stmt(toks, nxt, ind + '    ', out)
        out.append(ind + '}')
        return p
    raise ValueError('unexpected token: ' + kind)


def format_body(src, base='            '):
    src = src.strip()
    if src.startswith('do'):
        src = src[2:].lstrip()
    if src.startswith('{'):
        src = src[1:]
    toks = tokenize(src)
    out, p = [], 0
    while p < len(toks):
        p = emit_stmt(toks, p, base, out)
    return '\n'.join(out)


def gen(name, lookback):
    t = strip_comments(read(name))
    ii = t.find('/* Do the calculation using tight loops. */')
    jj = t.find('outIdx = 0;')
    init = t[ii:jj] if ii >= 0 else t[:jj]

    totals = parse_totals(init)
    used, varmap, decls = {}, {}, []
    for cvar, (setting, off) in totals.items():
        jv = java_var(cvar, setting, used)
        varmap[cvar] = jv
        decls.append('Total %s = new Total(TaCandleSettings.%s, %d, startIdx);'
                     % (jv, SETTING_JAVA[setting], off))

    body = format_body(loop_body(name, varmap))
    pen = 'double penetration' if name in PENETRATION else ''

    lines = ['    int[] %s(%s) {' % (name, pen),
             '        int[] out = TaUtil.zeros(n);',
             '        int startIdx = TaUtil.start(n, %d);' % lookback,
             '        if (startIdx < 0) return out;']
    lines += ['        ' + d for d in decls]
    lines += ['        ' + e for e in EXTRA_LOCALS.get(name, [])]
    lines.append('        for (int i = startIdx; i < n; i++) {')
    lines.append(body)
    lines += ['            %s.advance(i);' % v for v in varmap.values()]
    lines += ['        }', '        return out;', '    }']
    return '\n'.join(lines)


if __name__ == '__main__':
    lookbacks = {}
    for ln in open('lookbacks.txt', encoding='utf-8'):
        a, b = ln.split()
        lookbacks[a] = int(b)
    names = sorted(os.path.basename(p)[3:-2] for p in glob.glob('clean/ta_CDL*.c'))
    src = '\n\n'.join(gen(n, lookbacks[n]) for n in names)
    open('generated_patterns.java', 'w', encoding='utf-8').write(src)
    print('generated', len(names))
