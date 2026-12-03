const express = require('express');
const crypto = require('crypto');
const router = express.Router();
const { pool } = require('../db/pool');
const authMiddleware = require('../middleware/auth');
const { checkRead, checkEdit } = require('../middleware/ledgerAccess');

// meal-plan(식단) 앱 동기화. 로그인·장부 공유는 가계부 것을 그대로 쓰고 테이블만 meal_ 로 따로 둔다.
// 식단은 장부에 딸린다: 그 장부의 소유자·공유자가 같은 식단을 본다(권한도 장부 권한 그대로).
// 주고받는 모양은 meal-plan 레포 docs/sync-api.md 가 기준.

const SLOTS = ['LUNCH', 'DINNER'];
const DATE_RE = /^\d{4}-\d{2}-\d{2}$/;

const menuOut = m => ({
  serverId: m.id,
  name: m.name,
  isOut: m.is_out,
  updatedAt: Number(m.updated_at),
  isDeleted: m.is_deleted,
});
const planOut = p => ({
  serverId: p.id,
  menuServerId: p.menu_server_id,
  date: p.date,
  slot: p.slot,
  ord: p.ord,
  memo: p.memo,
  isOut: p.is_out,
  updatedAt: Number(p.updated_at),
  isDeleted: p.is_deleted,
});

// 새 행 넣기. 기기가 들고 온 serverId 가 이미 다른 장부의 것이면(장부를 바꿔 붙인 기기) 새 id 로 넣는다.
// params 는 id 를 뺀 나머지. 실제로 쓴 id 를 돌려준다.
async function insertFresh(db, table, wantedId, sql, params) {
  const taken = wantedId && (await db.query(`SELECT 1 FROM ${table} WHERE id = $1`, [wantedId])).rows.length > 0;
  const id = wantedId && !taken ? wantedId : crypto.randomUUID();
  await db.query(sql, [id, ...params]);
  return id;
}

// POST /api/meal/:ledgerId/push — 기기의 PENDING 항목을 서버로. menus 먼저, 그다음 plans.
// 충돌: 서버의 updated_at 이 기기의 localUpdatedAt 보다 최신이면 서버 승(conflict_server_wins + serverData)
router.post('/:ledgerId/push', authMiddleware, checkEdit, async (req, res) => {
  const ledgerId = req.params.ledgerId;
  const { menus = [], plans = [] } = req.body;
  const now = Date.now();
  const menuResults = [];
  const planResults = [];
  const menuIdByLocal = new Map(); // 이번 요청에서 정해진 메뉴 localId → serverId (plans 가 menuLocalId 로 가리킬 수 있게)

  const db = await pool.connect();
  try {
    await db.query('BEGIN');

    for (const m of menus) {
      const { localId, serverId, localUpdatedAt, isDeleted = false } = m;
      const isOut = !!m.isOut;
      const name = typeof m.name === 'string' ? m.name.trim() : '';
      const at = localUpdatedAt || now;
      const done = (id, status, serverData) => {
        menuIdByLocal.set(localId, id);
        menuResults.push(serverData ? { localId, serverId: id, status, serverData } : { localId, serverId: id, status });
      };

      const row = serverId
        ? (await db.query('SELECT * FROM meal_menus WHERE id = $1 AND ledger_id = $2', [serverId, ledgerId])).rows[0]
        : null;

      if (!row) {
        if (isDeleted) { done(serverId || crypto.randomUUID(), serverId ? 'updated' : 'created'); continue; }
        if (!name) { menuResults.push({ localId, serverId: serverId || null, status: 'rejected' }); continue; }
        // 두 기기가 같은 이름을 각자 새로 등록한 경우: 따로 만들지 않고 이미 있는 것에 붙인다
        const same = serverId ? null : (await db.query(
          'SELECT * FROM meal_menus WHERE ledger_id = $1 AND is_deleted = FALSE AND LOWER(name) = LOWER($2) LIMIT 1', [ledgerId, name]
        )).rows[0];
        if (same) { done(same.id, 'conflict_server_wins', menuOut(same)); continue; }
        const id = await insertFresh(db, 'meal_menus', serverId,
          'INSERT INTO meal_menus (id, ledger_id, name, is_out, updated_at, changed_at) VALUES ($1, $2, $3, $4, $5, $6)',
          [ledgerId, name, isOut, at, now]
        );
        done(id, 'created');
      } else if (Number(row.updated_at) > (localUpdatedAt || 0)) {
        done(row.id, 'conflict_server_wins', menuOut(row));
      } else if (isDeleted) {
        await db.query('UPDATE meal_menus SET is_deleted = TRUE, updated_at = $1, changed_at = $2 WHERE id = $3', [at, now, row.id]);
        done(row.id, 'updated');
      } else if (!name) {
        menuResults.push({ localId, serverId: row.id, status: 'rejected' });
      } else {
        await db.query(
          'UPDATE meal_menus SET name = $1, is_out = $2, is_deleted = FALSE, updated_at = $3, changed_at = $4 WHERE id = $5',
          [name, isOut, at, now, row.id]
        );
        done(row.id, 'updated');
      }
    }

    for (const p of plans) {
      const { localId, serverId, menuLocalId, date, slot, memo, localUpdatedAt, isDeleted = false } = p;
      const isOut = !!p.isOut;
      const menuServerId = p.menuServerId || menuIdByLocal.get(menuLocalId) || null;
      const ord = Number.isInteger(p.ord) ? p.ord : 0;
      const at = localUpdatedAt || now;
      const valid = menuServerId && DATE_RE.test(date || '') && SLOTS.includes(slot);
      const done = (id, status, serverData) =>
        planResults.push(serverData ? { localId, serverId: id, status, serverData } : { localId, serverId: id, status });

      const row = serverId
        ? (await db.query('SELECT * FROM meal_plans WHERE id = $1 AND ledger_id = $2', [serverId, ledgerId])).rows[0]
        : null;

      if (!row) {
        if (isDeleted) { done(serverId || crypto.randomUUID(), serverId ? 'updated' : 'created'); continue; }
        if (!valid) { done(serverId || null, 'rejected'); continue; }
        const id = await insertFresh(db, 'meal_plans', serverId,
          `INSERT INTO meal_plans (id, ledger_id, menu_server_id, date, slot, ord, memo, is_out, updated_at, changed_at)
           VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10)`,
          [ledgerId, menuServerId, date, slot, ord, memo || null, isOut, at, now]
        );
        done(id, 'created');
      } else if (Number(row.updated_at) > (localUpdatedAt || 0)) {
        done(row.id, 'conflict_server_wins', planOut(row));
      } else if (isDeleted) {
        await db.query('UPDATE meal_plans SET is_deleted = TRUE, updated_at = $1, changed_at = $2 WHERE id = $3', [at, now, row.id]);
        done(row.id, 'updated');
      } else if (!valid) {
        done(row.id, 'rejected');
      } else {
        await db.query(
          `UPDATE meal_plans SET menu_server_id = $1, date = $2, slot = $3, ord = $4, memo = $5, is_out = $6,
           is_deleted = FALSE, updated_at = $7, changed_at = $8 WHERE id = $9`,
          [menuServerId, date, slot, ord, memo || null, isOut, at, now, row.id]
        );
        done(row.id, 'updated');
      }
    }

    await db.query('COMMIT');
    res.json({ syncedAt: now, menus: menuResults, plans: planResults });
  } catch (err) {
    await db.query('ROLLBACK').catch(() => {});
    console.error('[meal/push]', err);
    res.status(500).json({ error: 'Internal server error' });
  } finally {
    db.release();
  }
});

// GET /api/meal/:ledgerId/pull?since=<지난번 응답의 syncedAt> — 그 뒤로 서버가 받은 변경.
// 서버가 받은 시각(changed_at) 기준이라 기기 시계가 틀리거나 오프라인에서 오래전에 고친 것도 빠지지 않는다.
// 경계의 같은 밀리초는 다시 올 수 있다(받는 쪽은 serverId 로 덮어쓰면 됨).
router.get('/:ledgerId/pull', authMiddleware, checkRead, async (req, res) => {
  const ledgerId = req.params.ledgerId;
  const since = parseInt(req.query.since || '0') || 0;
  const syncedAt = Date.now();

  try {
    const menus = (await pool.query(
      'SELECT * FROM meal_menus WHERE ledger_id = $1 AND changed_at >= $2', [ledgerId, since]
    )).rows;
    const plans = (await pool.query(
      'SELECT * FROM meal_plans WHERE ledger_id = $1 AND changed_at >= $2', [ledgerId, since]
    )).rows;
    res.json({ syncedAt, menus: menus.map(menuOut), plans: plans.map(planOut) });
  } catch (err) {
    console.error('[meal/pull]', err);
    res.status(500).json({ error: 'Internal server error' });
  }
});

module.exports = router;
