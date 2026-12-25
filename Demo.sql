-- ────────────────────────────────────────────────────────────────
-- 開發用示範資料（在 03_DB.sql 之後執行）。人物與資歷都是虛構的，請不要匯入正式資料庫。
-- ────────────────────────────────────────────────────────────────
INSERT INTO mentors (name, headline, bio, specialties, credentials, years, intro_video, is_published, sort_order) VALUES
('林書衡（示範）', '從財報讀懂一家公司，長期持有好企業', E'我相信投資的本質是買下一門生意。\n課程會帶你一步步讀懂損益表、資產負債表與現金流量表，建立自己的選股清單。', '基本面、財報分析、存股', E'2008｜進入投信擔任產業研究員\n2014｜管理台股中小型基金\n2020｜開始寫作與授課', 18, '1.mp4', TRUE, 1),
('周以寧（示範）', '用技術分析找到進出場的節奏', E'每一根 K 線都是市場情緒的紀錄。\n我會在盤後直播中，用當天的走勢說明支撐、壓力與量價關係。', '技術分析、波段操作、風險控管', E'2012｜期貨自營部交易員\n2017｜成立個人交易工作室\n2022｜開設技術分析課程', 14, '2.mp4', TRUE, 2),
('許知遠（示範）', '用 ETF 與資產配置，讓投資回到生活', E'大多數人需要的不是明牌，而是一份能長期執行的計畫。\n一起從目標、風險與時間開始，規劃自己的投資組合。', 'ETF、資產配置、退休規劃', E'2010｜銀行財富管理顧問\n2016｜取得國際理財規劃證照\n2021｜專職理財教育', 16, '3.mp4', TRUE, 3);

INSERT INTO courses (mentor_id, title, summary, description, level, price, is_published)
SELECT m.id, c.title, c.summary, c.description, c.level, c.price, TRUE
FROM (VALUES
    ('林書衡（示範）', '三張財報看懂一家公司', '從零開始讀懂損益表、資產負債表與現金流量表', E'適合第一次接觸財報的投資人。\n每個單元都會用一份實際財報練習。', '入門', 2400),
    ('周以寧（示範）', '量價關係實戰', '用成交量確認趨勢，提高進出場的把握', E'適合已經會看 K 線，想進一步判斷趨勢強弱的投資人。', '進階', 3600),
    ('許知遠（示範）', '打造自己的 ETF 組合', '從目標到配置比例，完成一份可以執行的計畫', E'課程結束後，你會有一份自己的投資計畫書。', '入門', 1800)
) AS c(mentor, title, summary, description, level, price) JOIN mentors m ON m.name = c.mentor;

INSERT INTO course_lessons (course_id, title, video_filename, is_preview, sort_order)
SELECT c.id, l.title, l.video, l.preview, l.sort
FROM courses c CROSS JOIN (VALUES ('課程導覽', '4.mp4', TRUE, 1), ('核心觀念', '5.mp4', FALSE, 2), ('案例練習', '6.mp4', FALSE, 3)) AS l(title, video, preview, sort)
WHERE c.title IN ('三張財報看懂一家公司', '量價關係實戰', '打造自己的 ETF 組合');
