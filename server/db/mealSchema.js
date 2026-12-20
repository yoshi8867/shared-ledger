const { pool } = require('./pool');

// meal-plan(식단) 앱 전용 테이블. 가계부 테이블과 한 DB를 쓰므로 전부 meal_ 접두어.
// 식단은 가계부 계정·장부와 상관없는 한 벌이다(한 집). 들어오는 열쇠는 동기화 비밀번호 하나(meal_auth).
// updated_at = 기기에서 고친 시각(ms, 충돌 판정용), changed_at = 서버가 받은 시각(ms, pull 커서용),
// updated_by = 마지막으로 올린 폰의 별명(누가 고쳤는지 DB에서만 구분)
const STATEMENTS = [
  `CREATE TABLE IF NOT EXISTS meal_auth (
     id INTEGER PRIMARY KEY,
     pw_hash TEXT NOT NULL,
     created_at BIGINT NOT NULL
   )`,
  `CREATE TABLE IF NOT EXISTS meal_menus (
     id TEXT PRIMARY KEY,
     name TEXT NOT NULL,
     is_out BOOLEAN NOT NULL DEFAULT FALSE,
     updated_at BIGINT NOT NULL,
     changed_at BIGINT NOT NULL,
     updated_by TEXT,
     is_deleted BOOLEAN NOT NULL DEFAULT FALSE
   )`,
  `CREATE TABLE IF NOT EXISTS meal_plans (
     id TEXT PRIMARY KEY,
     menu_server_id TEXT,              -- NULL = 메모만 있는 카드
     date TEXT NOT NULL,
     slot TEXT NOT NULL,
     ord INTEGER NOT NULL DEFAULT 0,
     memo TEXT,
     is_out BOOLEAN NOT NULL DEFAULT FALSE,
     updated_at BIGINT NOT NULL,
     changed_at BIGINT NOT NULL,
     updated_by TEXT,
     is_deleted BOOLEAN NOT NULL DEFAULT FALSE
   )`,
  // 처음 배포 때는 장부(ledger_id)에 딸린 모양이었다. 그 모양으로 이미 만들어진 테이블을 지금 모양으로 맞춘다
  'ALTER TABLE meal_menus DROP COLUMN IF EXISTS ledger_id',
  'ALTER TABLE meal_plans DROP COLUMN IF EXISTS ledger_id',
  'ALTER TABLE meal_menus ADD COLUMN IF NOT EXISTS updated_by TEXT',
  'ALTER TABLE meal_plans ADD COLUMN IF NOT EXISTS updated_by TEXT',
  'ALTER TABLE meal_plans ALTER COLUMN menu_server_id DROP NOT NULL',
  // 앱 설정 화면에서 보낸 버그 리포트·요청. done_at 이 NULL 이면 아직 처리 안 한 것
  `CREATE TABLE IF NOT EXISTS meal_feedback (
     id TEXT PRIMARY KEY,              -- 앱이 지은 uuid (재전송해도 한 줄)
     kind TEXT NOT NULL,               -- bug | request
     body TEXT NOT NULL,
     app_version TEXT,
     device TEXT,
     nick TEXT NOT NULL,
     created_at BIGINT NOT NULL,
     done_at BIGINT,
     done_note TEXT
   )`,
  'CREATE INDEX IF NOT EXISTS idx_meal_menus_changed ON meal_menus (changed_at)',
  'CREATE INDEX IF NOT EXISTS idx_meal_plans_changed ON meal_plans (changed_at)',
];

async function ensureMealSchema() {
  for (const sql of STATEMENTS) await pool.query(sql);
}

module.exports = { ensureMealSchema };
