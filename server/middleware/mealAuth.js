const crypto = require('crypto');
const bcrypt = require('bcrypt');
const { pool } = require('../db/pool');

// 식단 앱은 계정 로그인이 없다. 요청마다 동기화 비밀번호와 폰 별명을 헤더로 보낸다.
//   X-Meal-Password: 동기화 비밀번호
//   X-Meal-Nick:     폰 별명(encodeURIComponent). 누가 올렸는지 DB에 남기는 용도
// 비밀번호는 서버에 bcrypt 해시로만 둔다(meal_auth 한 줄). 아직 없으면 처음 온 비밀번호가 그대로 등록된다.
const MIN_PW = 8;
const MAX_FAILS = 10;                 // 같은 IP에서 10분 안에 이만큼 틀리면 잠깐 막는다
const FAIL_WINDOW = 10 * 60 * 1000;
const fails = new Map();              // ip -> { count, since }
let knownGood = null;                 // 맞는 비밀번호의 sha256. bcrypt를 요청마다 돌리지 않으려는 메모리 캐시

const sha = s => crypto.createHash('sha256').update(s).digest();
const clientIp = req => (req.headers['x-forwarded-for'] || '').split(',')[0].trim() || req.ip || '?';

async function mealAuth(req, res, next) {
  const pw = req.headers['x-meal-password'];
  let nick = '';
  try { nick = decodeURIComponent(req.headers['x-meal-nick'] || '').trim(); } catch { /* 깨진 인코딩 = 빈 별명 */ }

  if (!pw) return res.status(401).json({ error: '동기화 비밀번호가 필요합니다' });
  if (!nick || nick.length > 20) return res.status(400).json({ error: '별명(1~20자)이 필요합니다' });

  const ip = clientIp(req);
  const f = fails.get(ip);
  if (f && Date.now() - f.since > FAIL_WINDOW) fails.delete(ip);
  else if (f && f.count >= MAX_FAILS) return res.status(429).json({ error: '잠시 후 다시 시도하세요' });

  try {
    const digest = sha(pw);
    let ok = knownGood !== null && crypto.timingSafeEqual(digest, knownGood);
    if (!ok) {
      const row = (await pool.query('SELECT pw_hash FROM meal_auth WHERE id = 1')).rows[0];
      if (row) {
        ok = await bcrypt.compare(pw, row.pw_hash);
      } else if (pw.length >= MIN_PW) {
        // 처음 온 비밀번호를 등록. 동시에 두 요청이 와도 한 줄만 들어가고, 진 쪽은 아래에서 다시 대조한다
        await pool.query(
          'INSERT INTO meal_auth (id, pw_hash, created_at) VALUES (1, $1, $2) ON CONFLICT (id) DO NOTHING',
          [await bcrypt.hash(pw, 10), Date.now()]
        );
        const now = (await pool.query('SELECT pw_hash FROM meal_auth WHERE id = 1')).rows[0];
        ok = !!now && await bcrypt.compare(pw, now.pw_hash);
      }
      if (ok) knownGood = digest;
    }
    if (!ok) {
      const cur = fails.get(ip) || { count: 0, since: Date.now() };
      cur.count += 1;
      fails.set(ip, cur);
      return res.status(401).json({ error: '동기화 비밀번호가 올바르지 않습니다' });
    }
    req.mealNick = nick;
    next();
  } catch (err) {
    console.error('[mealAuth]', err);
    res.status(500).json({ error: 'Internal server error' });
  }
}

module.exports = mealAuth;
