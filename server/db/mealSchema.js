const { pool } = require('./pool');

// meal-plan(식단) 앱 전용 테이블. 가계부 테이블과 한 DB를 쓰므로 전부 meal_ 접두어.
// 식단은 장부(ledger)에 딸린다 → 그 장부를 같이 쓰는 사람끼리 식단도 같이 본다.
// updated_at = 기기에서 고친 시각(ms, 충돌 판정용), changed_at = 서버가 받은 시각(ms, pull 커서용)
const STATEMENTS = [
  `CREATE TABLE IF NOT EXISTS meal_menus (
     id TEXT PRIMARY KEY,
     ledger_id BIGINT NOT NULL REFERENCES ledgers(ledger_id) ON DELETE CASCADE,
     name TEXT NOT NULL,
     is_out BOOLEAN NOT NULL DEFAULT FALSE,
     updated_at BIGINT NOT NULL,
     changed_at BIGINT NOT NULL,
     is_deleted BOOLEAN NOT NULL DEFAULT FALSE
   )`,
  `CREATE TABLE IF NOT EXISTS meal_plans (
     id TEXT PRIMARY KEY,
     ledger_id BIGINT NOT NULL REFERENCES ledgers(ledger_id) ON DELETE CASCADE,
     menu_server_id TEXT NOT NULL,
     date TEXT NOT NULL,
     slot TEXT NOT NULL,
     ord INTEGER NOT NULL DEFAULT 0,
     memo TEXT,
     is_out BOOLEAN NOT NULL DEFAULT FALSE,
     updated_at BIGINT NOT NULL,
     changed_at BIGINT NOT NULL,
     is_deleted BOOLEAN NOT NULL DEFAULT FALSE
   )`,
  'CREATE INDEX IF NOT EXISTS idx_meal_menus_pull ON meal_menus (ledger_id, changed_at)',
  'CREATE INDEX IF NOT EXISTS idx_meal_plans_pull ON meal_plans (ledger_id, changed_at)',
];

async function ensureMealSchema() {
  for (const sql of STATEMENTS) await pool.query(sql);
}

module.exports = { ensureMealSchema };
