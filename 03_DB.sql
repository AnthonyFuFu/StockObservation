-- ────────────────────────────────────────────────────────────────
-- 會員、專家、訂閱、課程、訂單（在 01_DB.sql、02_DB.sql、Video.sql 之後執行，可重複執行）
-- ────────────────────────────────────────────────────────────────

-- 會員角色：MEMBER 一般會員、MENTOR 專家（可開直播）、ADMIN 後台管理員
ALTER TABLE users ADD COLUMN IF NOT EXISTS display_name VARCHAR(50);
ALTER TABLE users ADD COLUMN IF NOT EXISTS role         VARCHAR(10) NOT NULL DEFAULT 'MEMBER';
ALTER TABLE users ADD COLUMN IF NOT EXISTS is_active    BOOLEAN     NOT NULL DEFAULT TRUE;

-- 專家（授課者）
CREATE TABLE IF NOT EXISTS mentors (
    id            SERIAL PRIMARY KEY,
    user_id       INTEGER UNIQUE REFERENCES users(id) ON DELETE SET NULL,  -- 登入帳號；連結後才能開直播
    name          VARCHAR(50)  NOT NULL,                                   -- 姓名
    headline      VARCHAR(100) NOT NULL,                                   -- 一句話介紹
    bio           TEXT,                                                    -- 自我介紹
    specialties   VARCHAR(200),                                            -- 專長，以「、」分隔
    credentials   TEXT,                                                    -- 資歷，每行一項：年份｜內容
    years         INTEGER      NOT NULL DEFAULT 0,                         -- 投資年資
    intro_video   VARCHAR(255),                                            -- 介紹影片檔名（videos.filename）
    is_published  BOOLEAN      NOT NULL DEFAULT FALSE,                     -- 是否在前台顯示
    sort_order    INTEGER      NOT NULL DEFAULT 0,
    created_at    TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

-- 訂閱：會員訂閱專家後可以觀看其直播
CREATE TABLE IF NOT EXISTS subscriptions (
    user_id    INTEGER NOT NULL REFERENCES users(id)   ON DELETE CASCADE,
    mentor_id  INTEGER NOT NULL REFERENCES mentors(id) ON DELETE CASCADE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, mentor_id)
);
CREATE INDEX IF NOT EXISTS idx_subscriptions_mentor ON subscriptions (mentor_id);

-- 付費課程
CREATE TABLE IF NOT EXISTS courses (
    id           SERIAL PRIMARY KEY,
    mentor_id    INTEGER      NOT NULL REFERENCES mentors(id) ON DELETE RESTRICT,
    title        VARCHAR(100) NOT NULL,
    summary      VARCHAR(200) NOT NULL,                                    -- 列表上的簡短說明
    description  TEXT,                                                     -- 完整說明
    level        VARCHAR(10)  NOT NULL DEFAULT '入門',                     -- 入門、進階、專業
    price        INTEGER      NOT NULL CHECK (price >= 0),                 -- 售價（新台幣）
    is_published BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

-- 課程單元
CREATE TABLE IF NOT EXISTS course_lessons (
    id             SERIAL PRIMARY KEY,
    course_id      INTEGER      NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    title          VARCHAR(100) NOT NULL,
    video_filename VARCHAR(255) REFERENCES videos(filename) ON DELETE SET NULL,
    is_preview     BOOLEAN      NOT NULL DEFAULT FALSE,                    -- 未購買也能試看
    sort_order     INTEGER      NOT NULL DEFAULT 1
);
CREATE INDEX IF NOT EXISTS idx_lessons_course ON course_lessons (course_id, sort_order);
CREATE INDEX IF NOT EXISTS idx_lessons_video  ON course_lessons (video_filename);

-- 訂單：PENDING 待付款、PAID 已付款（可觀看）、CANCELLED 已取消
CREATE TABLE IF NOT EXISTS orders (
    id         SERIAL PRIMARY KEY,
    user_id    INTEGER     NOT NULL REFERENCES users(id)   ON DELETE RESTRICT,
    course_id  INTEGER     NOT NULL REFERENCES courses(id) ON DELETE RESTRICT,
    price      INTEGER     NOT NULL,                                       -- 下單當時的售價
    status     VARCHAR(10) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PAID', 'CANCELLED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    handled_at TIMESTAMP WITH TIME ZONE,                                   -- 確認付款或取消的時間
    handled_by INTEGER REFERENCES users(id) ON DELETE SET NULL             -- 處理的管理員
);
-- 同一位會員對同一門課只能有一張有效訂單
CREATE UNIQUE INDEX IF NOT EXISTS uq_orders_active ON orders (user_id, course_id) WHERE status <> 'CANCELLED';
