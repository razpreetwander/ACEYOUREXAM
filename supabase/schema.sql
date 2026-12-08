-- AceYourExam v1 Supabase Schema
-- Run in Supabase SQL Editor. Enables:
-- 1. Nightly 11:59 PM IST Batch Top-100 Leaderboard Snapshots (1 cached read per user!)
-- 2. Ephemeral Self-Destructing Peer Chat (deleted immediately upon recipient ACK + 24h TTL)
-- 3. Automatic Free-Tier Cooldown Protection for high-volume chat users
-- 4. Lightweight Single-Row Purchase Backup (optional Play Billing restore helper)

CREATE EXTENSION IF NOT EXISTS pgcrypto;
CREATE EXTENSION IF NOT EXISTS pg_cron;

-- =========================================================
-- 1. LEADERBOARD (Daily Study Input + 11:59 PM Batch Snapshots)
-- =========================================================
CREATE TABLE IF NOT EXISTS public.leaderboard_daily_inputs (
    day_key DATE NOT NULL DEFAULT ((NOW() AT TIME ZONE 'Asia/Kolkata')::DATE),
    uid TEXT NOT NULL,
    display_name TEXT NOT NULL DEFAULT 'Aspirant',
    username TEXT NOT NULL DEFAULT '@aspirant',
    target_exam TEXT NOT NULL DEFAULT 'Competitive',
    user_digit INT NOT NULL DEFAULT 1,
    avatar_bg_color BIGINT NOT NULL DEFAULT 4278355143,
    user_char_id INT NOT NULL DEFAULT 0,
    user_pose_index INT NOT NULL DEFAULT 1,
    study_minutes INT NOT NULL DEFAULT 0,
    tests_completed INT NOT NULL DEFAULT 0,
    total_score DOUBLE PRECISION NOT NULL DEFAULT 0,
    accuracy INT NOT NULL DEFAULT 0,
    streak_days INT NOT NULL DEFAULT 0,
    points DOUBLE PRECISION GENERATED ALWAYS AS (
        (study_minutes * 1.5) + (total_score * 2.0) + (tests_completed * 10.0)
    ) STORED,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (day_key, uid)
);

CREATE INDEX IF NOT EXISTS idx_lb_inputs_day_points
    ON public.leaderboard_daily_inputs (day_key, points DESC);

CREATE TABLE IF NOT EXISTS public.leaderboard_snapshots (
    window_key TEXT PRIMARY KEY, -- 'daily', 'weekly', 'all_time'
    snapshot_date DATE NOT NULL,
    top_users JSONB NOT NULL DEFAULT '[]'::JSONB,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Nightly Batch Aggregator (Runs at 11:59 PM IST = 18:29 UTC)
CREATE OR REPLACE FUNCTION public.compute_nightly_leaderboard_snapshots()
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_today_ist DATE := (NOW() AT TIME ZONE 'Asia/Kolkata')::DATE;
    v_daily_json JSONB;
    v_weekly_json JSONB;
    v_alltime_json JSONB;
BEGIN
    -- Today / Nightly Cutoff Snapshot (Top 100)
    SELECT COALESCE(jsonb_agg(row_to_json(t)), '[]'::JSONB)
    INTO v_daily_json
    FROM (
        SELECT
            ROW_NUMBER() OVER (ORDER BY points DESC, study_minutes DESC, updated_at ASC) AS rank,
            uid, display_name, username, target_exam, user_digit,
            avatar_bg_color, user_char_id, user_pose_index,
            study_minutes, tests_completed, total_score, accuracy, streak_days, points
        FROM public.leaderboard_daily_inputs
        WHERE day_key = v_today_ist
        ORDER BY points DESC, study_minutes DESC
        LIMIT 100
    ) t;

    INSERT INTO public.leaderboard_snapshots (window_key, snapshot_date, top_users, updated_at)
    VALUES ('daily', v_today_ist, v_daily_json, NOW())
    ON CONFLICT (window_key) DO UPDATE
        SET snapshot_date = EXCLUDED.snapshot_date,
            top_users = EXCLUDED.top_users,
            updated_at = NOW();

    -- Weekly (Last 7 days summed)
    SELECT COALESCE(jsonb_agg(row_to_json(w)), '[]'::JSONB)
    INTO v_weekly_json
    FROM (
        SELECT
            ROW_NUMBER() OVER (ORDER BY SUM(points) DESC) AS rank,
            uid,
            MAX(display_name) AS display_name,
            MAX(username) AS username,
            MAX(target_exam) AS target_exam,
            MAX(user_digit) AS user_digit,
            MAX(avatar_bg_color) AS avatar_bg_color,
            MAX(user_char_id) AS user_char_id,
            MAX(user_pose_index) AS user_pose_index,
            SUM(study_minutes)::INT AS study_minutes,
            SUM(tests_completed)::INT AS tests_completed,
            SUM(total_score) AS total_score,
            ROUND(AVG(accuracy))::INT AS accuracy,
            MAX(streak_days) AS streak_days,
            SUM(points) AS points
        FROM public.leaderboard_daily_inputs
        WHERE day_key >= (v_today_ist - INTERVAL '6 days')::DATE
        GROUP BY uid
        ORDER BY SUM(points) DESC
        LIMIT 100
    ) w;

    INSERT INTO public.leaderboard_snapshots (window_key, snapshot_date, top_users, updated_at)
    VALUES ('weekly', v_today_ist, v_weekly_json, NOW())
    ON CONFLICT (window_key) DO UPDATE
        SET snapshot_date = EXCLUDED.snapshot_date,
            top_users = EXCLUDED.top_users,
            updated_at = NOW();

    -- 30-Day / All-Time Active Top 100
    SELECT COALESCE(jsonb_agg(row_to_json(a)), '[]'::JSONB)
    INTO v_alltime_json
    FROM (
        SELECT
            ROW_NUMBER() OVER (ORDER BY SUM(points) DESC) AS rank,
            uid,
            MAX(display_name) AS display_name,
            MAX(username) AS username,
            MAX(target_exam) AS target_exam,
            MAX(user_digit) AS user_digit,
            MAX(avatar_bg_color) AS avatar_bg_color,
            MAX(user_char_id) AS user_char_id,
            MAX(user_pose_index) AS user_pose_index,
            SUM(study_minutes)::INT AS study_minutes,
            SUM(tests_completed)::INT AS tests_completed,
            SUM(total_score) AS total_score,
            ROUND(AVG(accuracy))::INT AS accuracy,
            MAX(streak_days) AS streak_days,
            SUM(points) AS points
        FROM public.leaderboard_daily_inputs
        GROUP BY uid
        ORDER BY SUM(points) DESC
        LIMIT 100
    ) a;

    INSERT INTO public.leaderboard_snapshots (window_key, snapshot_date, top_users, updated_at)
    VALUES ('all_time', v_today_ist, v_alltime_json, NOW())
    ON CONFLICT (window_key) DO UPDATE
        SET snapshot_date = EXCLUDED.snapshot_date,
            top_users = EXCLUDED.top_users,
            updated_at = NOW();

    -- Prune old daily inputs beyond 30 days to keep DB < 50MB
    DELETE FROM public.leaderboard_daily_inputs
    WHERE day_key < (v_today_ist - INTERVAL '30 days')::DATE;
END;
$$;

-- =========================================================
-- 2. EPHEMERAL SELF-DESTRUCTING PEER CHAT & ANTI-FLOOD QUOTAS
-- =========================================================
CREATE TABLE IF NOT EXISTS public.user_chat_profiles (
    uid TEXT PRIMARY KEY,
    username TEXT UNIQUE NOT NULL,
    display_name TEXT NOT NULL,
    target_exam TEXT DEFAULT 'Competitive',
    user_digit INT DEFAULT 1,
    avatar_bg_color BIGINT DEFAULT 4280650987,
    user_char_id INT DEFAULT 0,
    user_pose_index INT DEFAULT 0,
    updated_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.ephemeral_messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sender_uid TEXT NOT NULL,
    receiver_uid TEXT NOT NULL,
    sender_name TEXT NOT NULL,
    channel_key TEXT NOT NULL,
    body TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL DEFAULT (NOW() + INTERVAL '24 hours')
);

CREATE INDEX IF NOT EXISTS idx_eph_msg_receiver_created
    ON public.ephemeral_messages (receiver_uid, created_at ASC);

CREATE TABLE IF NOT EXISTS public.user_chat_quotas (
    uid TEXT PRIMARY KEY,
    window_start TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    msg_count_window INT NOT NULL DEFAULT 0,
    daily_date DATE NOT NULL DEFAULT ((NOW() AT TIME ZONE 'Asia/Kolkata')::DATE),
    msg_count_daily INT NOT NULL DEFAULT 0,
    cooldown_until TIMESTAMPTZ
);

-- Atomic Send with Rate-Limit & Storage Pressure Cooldown Timer
CREATE OR REPLACE FUNCTION public.send_ephemeral_message(
    p_sender_uid TEXT,
    p_receiver_uid TEXT,
    p_sender_name TEXT,
    p_channel_key TEXT,
    p_body TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_now TIMESTAMPTZ := NOW();
    v_today DATE := (v_now AT TIME ZONE 'Asia/Kolkata')::DATE;
    v_quota public.user_chat_quotas%ROWTYPE;
    v_global_queue_count BIGINT;
    v_cooldown_secs INT;
    v_new_id UUID;
BEGIN
    IF LENGTH(COALESCE(p_body, '')) = 0 OR LENGTH(p_body) > 1200 THEN
        RETURN jsonb_build_object('ok', false, 'reason', 'Message must be 1..1200 characters.', 'cooldown_seconds', 0);
    END IF;

    INSERT INTO public.user_chat_quotas (uid, window_start, msg_count_window, daily_date, msg_count_daily)
    VALUES (p_sender_uid, v_now, 0, v_today, 0)
    ON CONFLICT (uid) DO NOTHING;

    SELECT * INTO v_quota FROM public.user_chat_quotas WHERE uid = p_sender_uid FOR UPDATE;

    IF v_quota.cooldown_until IS NOT NULL AND v_quota.cooldown_until > v_now THEN
        v_cooldown_secs := GREATEST(1, CEIL(EXTRACT(EPOCH FROM (v_quota.cooldown_until - v_now)))::INT);
        RETURN jsonb_build_object(
            'ok', false,
            'reason', 'Free-tier chat limit cooldown active. Please wait.',
            'cooldown_seconds', v_cooldown_secs
        );
    END IF;

    -- Reset sliding 1-minute window & daily counter if expired
    IF v_quota.window_start < (v_now - INTERVAL '1 minute') THEN
        v_quota.window_start := v_now;
        v_quota.msg_count_window := 0;
    END IF;
    IF v_quota.daily_date <> v_today THEN
        v_quota.daily_date := v_today;
        v_quota.msg_count_daily := 0;
    END IF;

    -- Global DB backlog check: tighten quota if undelivered backlog grows large
    SELECT COUNT(*) INTO v_global_queue_count FROM public.ephemeral_messages;

    IF v_quota.msg_count_window >= 25 OR v_quota.msg_count_daily >= 500 OR (v_global_queue_count > 100000 AND v_quota.msg_count_window >= 8) THEN
        UPDATE public.user_chat_quotas
        SET cooldown_until = v_now + INTERVAL '3 minutes',
            window_start = v_quota.window_start,
            msg_count_window = v_quota.msg_count_window,
            daily_date = v_quota.daily_date,
            msg_count_daily = v_quota.msg_count_daily
        WHERE uid = p_sender_uid;

        RETURN jsonb_build_object(
            'ok', false,
            'reason', 'High usage rate limit reached. Timer active to keep server within free limits.',
            'cooldown_seconds', 180
        );
    END IF;

    INSERT INTO public.ephemeral_messages (sender_uid, receiver_uid, sender_name, channel_key, body)
    VALUES (p_sender_uid, p_receiver_uid, LEFT(p_sender_name, 80), LEFT(p_channel_key, 120), p_body)
    RETURNING id INTO v_new_id;

    UPDATE public.user_chat_quotas
    SET window_start = v_quota.window_start,
        msg_count_window = v_quota.msg_count_window + 1,
        daily_date = v_quota.daily_date,
        msg_count_daily = v_quota.msg_count_daily + 1,
        cooldown_until = NULL
    WHERE uid = p_sender_uid;

    RETURN jsonb_build_object('ok', true, 'id', v_new_id::TEXT, 'cooldown_seconds', 0);
END;
$$;

-- Atomic Deliver & Delete Immediately (Self-Destruct on Receiver Fetch)
CREATE OR REPLACE FUNCTION public.pop_ephemeral_messages(p_receiver_uid TEXT)
RETURNS TABLE (
    id UUID,
    sender_uid TEXT,
    receiver_uid TEXT,
    sender_name TEXT,
    channel_key TEXT,
    body TEXT,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
BEGIN
    RETURN QUERY
    DELETE FROM public.ephemeral_messages m
    WHERE m.receiver_uid = p_receiver_uid
    RETURNING m.id, m.sender_uid, m.receiver_uid, m.sender_name, m.channel_key, m.body, m.created_at;
END;
$$;

-- =========================================================
-- 3. SINGLE-ROW PURCHASE BACKUP (Optional Play Billing Sync)
-- =========================================================
CREATE TABLE IF NOT EXISTS public.user_purchase_backups (
    uid TEXT PRIMARY KEY,
    diamonds BIGINT NOT NULL DEFAULT 0,
    unlock_all BOOLEAN NOT NULL DEFAULT FALSE,
    unlocked_folder_ids JSONB NOT NULL DEFAULT '[]'::JSONB,
    purchased_test_ids JSONB NOT NULL DEFAULT '[]'::JSONB,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Seed empty initial snapshot rows so first-day client reads return cleanly
INSERT INTO public.leaderboard_snapshots (window_key, snapshot_date, top_users)
VALUES
    ('daily', (NOW() AT TIME ZONE 'Asia/Kolkata')::DATE, '[]'::JSONB),
    ('weekly', (NOW() AT TIME ZONE 'Asia/Kolkata')::DATE, '[]'::JSONB),
    ('all_time', (NOW() AT TIME ZONE 'Asia/Kolkata')::DATE, '[]'::JSONB)
ON CONFLICT (window_key) DO NOTHING;

-- =========================================================
-- 4. CRON SCHEDULES & ROW LEVEL SECURITY / PERMISSIONS
-- =========================================================
-- Idempotent unschedule/reschedule for clean re-runs in SQL Editor
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM cron.job WHERE jobname = 'nightly-leaderboard-1159-ist') THEN
        PERFORM cron.unschedule('nightly-leaderboard-1159-ist');
    END IF;
    IF EXISTS (SELECT 1 FROM cron.job WHERE jobname = 'cleanup-expired-ephemeral-chat') THEN
        PERFORM cron.unschedule('cleanup-expired-ephemeral-chat');
    END IF;
END $$;

-- Nightly leaderboard batch aggregation at 11:59 PM IST (18:29 UTC)
SELECT cron.schedule(
    'nightly-leaderboard-1159-ist',
    '29 18 * * *',
    $$SELECT public.compute_nightly_leaderboard_snapshots();$$
);

-- Cleanup stale undelivered ephemeral chat every 15 mins
SELECT cron.schedule(
    'cleanup-expired-ephemeral-chat',
    '*/15 * * * *',
    $$DELETE FROM public.ephemeral_messages WHERE expires_at < NOW();$$
);

-- RLS Policies & Role Grants for sb_publishable_ / anon key clients
ALTER TABLE public.leaderboard_daily_inputs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.leaderboard_snapshots ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_chat_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ephemeral_messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_chat_quotas ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_purchase_backups ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS lb_inputs_upsert ON public.leaderboard_daily_inputs;
CREATE POLICY lb_inputs_upsert ON public.leaderboard_daily_inputs FOR ALL TO anon, authenticated USING (true) WITH CHECK (true);

DROP POLICY IF EXISTS lb_snapshots_read ON public.leaderboard_snapshots;
CREATE POLICY lb_snapshots_read ON public.leaderboard_snapshots FOR SELECT TO anon, authenticated USING (true);

DROP POLICY IF EXISTS chat_profiles_rw ON public.user_chat_profiles;
CREATE POLICY chat_profiles_rw ON public.user_chat_profiles FOR ALL TO anon, authenticated USING (true) WITH CHECK (true);

DROP POLICY IF EXISTS purchase_backups_rw ON public.user_purchase_backups;
CREATE POLICY purchase_backups_rw ON public.user_purchase_backups FOR ALL TO anon, authenticated USING (true) WITH CHECK (true);

GRANT USAGE ON SCHEMA public TO anon, authenticated;
GRANT SELECT, INSERT, UPDATE ON public.leaderboard_daily_inputs TO anon, authenticated;
GRANT SELECT ON public.leaderboard_snapshots TO anon, authenticated;
GRANT SELECT, INSERT, UPDATE ON public.user_chat_profiles TO anon, authenticated;
GRANT SELECT, INSERT, UPDATE ON public.user_purchase_backups TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.send_ephemeral_message(TEXT, TEXT, TEXT, TEXT, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.pop_ephemeral_messages(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.compute_nightly_leaderboard_snapshots() TO postgres, service_role;
