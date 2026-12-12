-- =============================================================================
-- ExamWizards Presentation Seed Data (Maharashtra: Engineering CS + 11th/12th HSC/MHT-CET)
-- =============================================================================
-- IMPORTANT:
--   * Cleans ALL non-admin data first before inserting fresh presentation data.
--   * Does NOT delete existing admin user(s) and does NOT create any admin account.
--   * Login password for ALL seeded instructors and students: Password@123
--     (Verified Spring Security BCryptPasswordEncoder(10) hash below.)
--
-- Usage:
--   USE examwizards;
--   SOURCE backend/src/main/resources/db/manual/examwizards_seed_demo_data.sql;
--   (Or paste directly into MySQL Workbench / Azure Query Editor.)
-- =============================================================================

SET NAMES utf8mb4;
SET @prev_safe_updates := @@SQL_SAFE_UPDATES;
SET SQL_SAFE_UPDATES = 0;

-- -----------------------------------------------------------------------------
-- 1. CLEAN ALL NON-ADMIN DATA (preserves existing admin accounts safely)
-- -----------------------------------------------------------------------------
DELETE FROM question_correct_options;
DELETE FROM exam_option;
DELETE FROM question;
DELETE FROM result;
DELETE FROM enrollments;
DELETE FROM course_allowed_emails;
DELETE FROM exam;
DELETE FROM courses;
DELETE FROM verification_tokens
WHERE user_id NOT IN (
    SELECT id FROM users
    WHERE LOWER(REPLACE(COALESCE(role, ''), 'ROLE_', '')) = 'admin'
);
DELETE FROM reviews;
DELETE FROM contact_message;
DELETE FROM users
WHERE LOWER(REPLACE(COALESCE(role, ''), 'ROLE_', '')) <> 'admin';

-- Verified BCrypt hash for plaintext: Password@123
SET @pwd_demo := '$2a$10$K/8QURXfubKFsMMVXSbFBuHQklUKacjv.7EpHjIdy/9wWsCOMxhk2';

-- -----------------------------------------------------------------------------
-- 2. USERS — 4 Instructors + 15 Students (Maharashtrian names, NO admin created)
-- -----------------------------------------------------------------------------
INSERT INTO users (username, email, password, role, full_name, phone_number, gender, email_verified) VALUES
-- Instructors (Engineering CS & 11th/12th HSC Science)
('prof_deshmukh',   'makarand.deshmukh@gmail.com',   @pwd_demo, 'instructor', 'Prof. Makarand Deshmukh',  '9822011223', 'male',   1),
('prof_kulkarni',   'snehal.kulkarni@gmail.com',     @pwd_demo, 'instructor', 'Dr. Snehal Kulkarni',      '9823044556', 'female', 1),
('prof_joshi',      'vivek.joshi@gmail.com',         @pwd_demo, 'instructor', 'Prof. Vivek Joshi',        '9821077889', 'male',   1),
('prof_patwardhan', 'ashwini.patwardhan@gmail.com',  @pwd_demo, 'instructor', 'Prof. Ashwini Patwardhan', '9765099881', 'female', 1),

-- Students (Pune, Alandi, Mumbai, Thane, Nashik, Kolhapur, Nagpur, Satara, Chh. Sambhajinagar)
('aarav_shinde',     'aarav.shinde@gmail.com',     @pwd_demo, 'student', 'Aarav Shinde',     '9890112233', 'male',   1),
('ananya_patil',     'ananya.patil@gmail.com',     @pwd_demo, 'student', 'Ananya Patil',     '9890223344', 'female', 1),
('rohan_jadhav',     'rohan.jadhav@gmail.com',     @pwd_demo, 'student', 'Rohan Jadhav',     '9822334455', 'male',   1),
('sayali_kadam',     'sayali.kadam@gmail.com',     @pwd_demo, 'student', 'Sayali Kadam',     '9766445566', 'female', 1),
('omkar_bhosale',    'omkar.bhosale@gmail.com',    @pwd_demo, 'student', 'Omkar Bhosale',    '9370556677', 'male',   1),
('sakshi_more',      'sakshi.more@gmail.com',      @pwd_demo, 'student', 'Sakshi More',      '9881667788', 'female', 1),
('prathamesh_pawar', 'prathamesh.pawar@gmail.com', @pwd_demo, 'student', 'Prathamesh Pawar', '9098778899', 'male',   1),
('gauri_chavan',     'gauri.chavan@gmail.com',     @pwd_demo, 'student', 'Gauri Chavan',     '9156889900', 'female', 1),
('siddharth_sawant', 'siddharth.sawant@gmail.com', @pwd_demo, 'student', 'Siddharth Sawant', '9820990011', 'male',   1),
('tanvi_gokhale',    'tanvi.gokhale@gmail.com',    @pwd_demo, 'student', 'Tanvi Gokhale',    '9765101122', 'female', 1),
('aditya_nikam',     'aditya.nikam@gmail.com',     @pwd_demo, 'student', 'Aditya Nikam',     '9922212233', 'male',   1),
('pooja_kale',       'pooja.kale@gmail.com',       @pwd_demo, 'student', 'Pooja Kale',       '9422323344', 'female', 1),
('tejas_mane',       'tejas.mane@gmail.com',       @pwd_demo, 'student', 'Tejas Mane',       '9552434455', 'male',   1),
('rutuja_ghorpade',  'rutuja.ghorpade@gmail.com',  @pwd_demo, 'student', 'Rutuja Ghorpade',  '9604545566', 'female', 1),
('kunal_thakare',    'kunal.thakare@gmail.com',    @pwd_demo, 'student', 'Kunal Thakare',    '9850656677', 'male',   0);

-- Cache user IDs cleanly for deterministic wiring
SET @i_deshmukh   := (SELECT id FROM users WHERE username = 'prof_deshmukh'   LIMIT 1);
SET @i_kulkarni   := (SELECT id FROM users WHERE username = 'prof_kulkarni'   LIMIT 1);
SET @i_joshi      := (SELECT id FROM users WHERE username = 'prof_joshi'      LIMIT 1);
SET @i_patwardhan := (SELECT id FROM users WHERE username = 'prof_patwardhan' LIMIT 1);

SET @s_aarav      := (SELECT id FROM users WHERE username = 'aarav_shinde'     LIMIT 1);
SET @s_ananya     := (SELECT id FROM users WHERE username = 'ananya_patil'     LIMIT 1);
SET @s_rohan      := (SELECT id FROM users WHERE username = 'rohan_jadhav'     LIMIT 1);
SET @s_sayali     := (SELECT id FROM users WHERE username = 'sayali_kadam'     LIMIT 1);
SET @s_omkar      := (SELECT id FROM users WHERE username = 'omkar_bhosale'    LIMIT 1);
SET @s_sakshi     := (SELECT id FROM users WHERE username = 'sakshi_more'      LIMIT 1);
SET @s_prathamesh := (SELECT id FROM users WHERE username = 'prathamesh_pawar' LIMIT 1);
SET @s_gauri      := (SELECT id FROM users WHERE username = 'gauri_chavan'     LIMIT 1);
SET @s_siddharth  := (SELECT id FROM users WHERE username = 'siddharth_sawant' LIMIT 1);
SET @s_tanvi      := (SELECT id FROM users WHERE username = 'tanvi_gokhale'    LIMIT 1);
SET @s_aditya     := (SELECT id FROM users WHERE username = 'aditya_nikam'     LIMIT 1);
SET @s_pooja      := (SELECT id FROM users WHERE username = 'pooja_kale'       LIMIT 1);
SET @s_tejas      := (SELECT id FROM users WHERE username = 'tejas_mane'       LIMIT 1);
SET @s_rutuja     := (SELECT id FROM users WHERE username = 'rutuja_ghorpade'  LIMIT 1);
SET @s_kunal      := (SELECT id FROM users WHERE username = 'kunal_thakare'    LIMIT 1);

-- -----------------------------------------------------------------------------
-- 2B. ENSURE NEWER SCHEMA COLUMNS EXIST ON OLDER MYSQL INSTANCES (idempotent)
-- -----------------------------------------------------------------------------
SET @ddl := IF(
    (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND LOWER(table_name) = 'courses' AND LOWER(column_name) = 'version') > 0,
    'SELECT 1', 'ALTER TABLE courses ADD COLUMN version BIGINT NOT NULL DEFAULT 0'
);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := IF(
    (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND LOWER(table_name) = 'exam' AND LOWER(column_name) = 'version') > 0,
    'SELECT 1', 'ALTER TABLE exam ADD COLUMN version BIGINT NOT NULL DEFAULT 0'
);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := IF(
    (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND LOWER(table_name) = 'enrollments' AND LOWER(column_name) = 'version') > 0,
    'SELECT 1', 'ALTER TABLE enrollments ADD COLUMN version BIGINT NOT NULL DEFAULT 0'
);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := IF(
    (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND LOWER(table_name) = 'enrollments' AND LOWER(column_name) = 'razorpay_order_id') > 0,
    'SELECT 1', 'ALTER TABLE enrollments ADD COLUMN razorpay_order_id VARCHAR(100) NULL'
);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := IF(
    (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND LOWER(table_name) = 'contact_message' AND LOWER(column_name) = 'reference_number') > 0,
    'SELECT 1', 'ALTER TABLE contact_message ADD COLUMN reference_number VARCHAR(50) NULL'
);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- -----------------------------------------------------------------------------
-- 3. COURSES (8 courses: Engineering CS + 11th/12th HSC/MHT-CET; Free/Paid/Private)
-- -----------------------------------------------------------------------------
INSERT INTO courses (name, instructor_id, visibility, pricing, price, description, version) VALUES
-- Engineering Computer Science (SPPU & MU patterns)
('Data Structures & Algorithms – SE Comp (SPPU)', @i_deshmukh, 'PUBLIC', 'FREE', NULL,
 'Arrays, stacks, queues, linked lists, binary trees, graphs, sorting and hashing aligned with SPPU Second Year Computer Engineering syllabus and Pune–Mumbai campus interviews.', 0),

('Database Management Systems – TE Comp (SPPU)', @i_kulkarni, 'PUBLIC', 'FREE', NULL,
 'ER modelling, BCNF & 3NF normalization, SQL joins, indexing, B+ trees and ACID transactions designed for SPPU TE Computer Engineering internal and university exams.', 0),

('GATE CS & Engineering Core Test Series', @i_deshmukh, 'PUBLIC', 'PAID', 499.00,
 'Full-length technical test series covering Operating Systems, Computer Networks, TOC, Compiler Design and Algorithms for BE/BTech CS students across Maharashtra.', 0),

('MITAOE Final Year Placement Aptitude Batch', @i_kulkarni, 'PRIVATE', 'FREE', NULL,
 'Invite-only campus placement preparation batch for Alandi & Pune CS final-year students focusing on DSA, DBMS, OOP and CS core MCQs.', 0),

-- Class 11th & 12th HSC Science + MHT-CET Track
('Class 12 HSC Physics – Maharashtra State Board', @i_joshi, 'PUBLIC', 'FREE', NULL,
 'Rotational dynamics, mechanical properties of fluids, wave optics, electrostatics and dual nature of radiation aligned with Class 12 Maharashtra HSC Board textbook.', 0),

('Class 11 HSC Computer Science (C++ & Logic)', @i_patwardhan, 'PUBLIC', 'FREE', NULL,
 'Number systems, Boolean algebra, logic gates, C++ control structures, arrays and functions for Class 11 Maharashtra State Board Computer Science Paper I & II.', 0),

('Class 12 MHT-CET PCM Crash Revision Series', @i_joshi, 'PUBLIC', 'PAID', 349.00,
 'High-yield MHT-CET mock drills covering Class 11 & 12 Physics, Chemistry and Mathematics speed MCQs with Maharashtra State CET Cell pattern timing.', 0),

('Class 12 HSC Board Chemistry & IT Target 95+', @i_patwardhan, 'PRIVATE', 'FREE', NULL,
 'Targeted junior college batch covering Electrochemistry, Chemical Kinetics, Solid State, Coordination Compounds and HSC Class 12 Information Technology HTML5/JS.', 0);

SET @c_dsa   := (SELECT id FROM courses WHERE name = 'Data Structures & Algorithms – SE Comp (SPPU)'     LIMIT 1);
SET @c_dbms  := (SELECT id FROM courses WHERE name = 'Database Management Systems – TE Comp (SPPU)'     LIMIT 1);
SET @c_gate  := (SELECT id FROM courses WHERE name = 'GATE CS & Engineering Core Test Series'            LIMIT 1);
SET @c_place := (SELECT id FROM courses WHERE name = 'MITAOE Final Year Placement Aptitude Batch'        LIMIT 1);
SET @c_phy12 := (SELECT id FROM courses WHERE name = 'Class 12 HSC Physics – Maharashtra State Board'     LIMIT 1);
SET @c_cs11  := (SELECT id FROM courses WHERE name = 'Class 11 HSC Computer Science (C++ & Logic)'       LIMIT 1);
SET @c_cet12 := (SELECT id FROM courses WHERE name = 'Class 12 MHT-CET PCM Crash Revision Series'         LIMIT 1);
SET @c_hscpr := (SELECT id FROM courses WHERE name = 'Class 12 HSC Board Chemistry & IT Target 95+'      LIMIT 1);

-- Allow-listed emails for Private Courses (Course 4 & Course 8)
INSERT INTO course_allowed_emails (course_id, email) VALUES
(@c_place, 'aarav.shinde@gmail.com'),
(@c_place, 'ananya.patil@gmail.com'),
(@c_place, 'rohan.jadhav@gmail.com'),
(@c_place, 'sayali.kadam@gmail.com'),
(@c_place, 'omkar.bhosale@gmail.com'),
(@c_place, 'sakshi.more@gmail.com'),
(@c_place, 'prathamesh.pawar@gmail.com'),
(@c_place, 'gauri.chavan@gmail.com'),
(@c_hscpr, 'siddharth.sawant@gmail.com'),
(@c_hscpr, 'tanvi.gokhale@gmail.com'),
(@c_hscpr, 'aditya.nikam@gmail.com'),
(@c_hscpr, 'pooja.kale@gmail.com'),
(@c_hscpr, 'tejas.mane@gmail.com'),
(@c_hscpr, 'rutuja.ghorpade@gmail.com'),
(@c_hscpr, 'aarav.shinde@gmail.com');

-- -----------------------------------------------------------------------------
-- 4. ENROLLMENTS (spread across past 4 months for Admin User Growth analytics)
-- -----------------------------------------------------------------------------
INSERT INTO enrollments (student_id, course_id, enrollment_date, status, payment_transaction_id, razorpay_order_id, created_at, updated_at, version) VALUES
-- DSA Free Course (12 enrolled students)
(@s_aarav,      @c_dsa, DATE_SUB(NOW(6), INTERVAL 98 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 98 DAY), NOW(6), 0),
(@s_ananya,     @c_dsa, DATE_SUB(NOW(6), INTERVAL 92 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 92 DAY), NOW(6), 0),
(@s_rohan,      @c_dsa, DATE_SUB(NOW(6), INTERVAL 85 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 85 DAY), NOW(6), 0),
(@s_sayali,     @c_dsa, DATE_SUB(NOW(6), INTERVAL 66 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 66 DAY), NOW(6), 0),
(@s_omkar,      @c_dsa, DATE_SUB(NOW(6), INTERVAL 54 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 54 DAY), NOW(6), 0),
(@s_sakshi,     @c_dsa, DATE_SUB(NOW(6), INTERVAL 42 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 42 DAY), NOW(6), 0),
(@s_prathamesh, @c_dsa, DATE_SUB(NOW(6), INTERVAL 33 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 33 DAY), NOW(6), 0),
(@s_gauri,      @c_dsa, DATE_SUB(NOW(6), INTERVAL 25 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 25 DAY), NOW(6), 0),
(@s_siddharth,  @c_dsa, DATE_SUB(NOW(6), INTERVAL 18 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 18 DAY), NOW(6), 0),
(@s_tanvi,      @c_dsa, DATE_SUB(NOW(6), INTERVAL 11 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 11 DAY), NOW(6), 0),
(@s_aditya,     @c_dsa, DATE_SUB(NOW(6), INTERVAL 6 DAY),  'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 6 DAY),  NOW(6), 0),
(@s_pooja,      @c_dsa, DATE_SUB(NOW(6), INTERVAL 2 DAY),  'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 2 DAY),  NOW(6), 0),

-- DBMS Free Course (11 enrolled)
(@s_aarav,      @c_dbms, DATE_SUB(NOW(6), INTERVAL 76 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 76 DAY), NOW(6), 0),
(@s_ananya,     @c_dbms, DATE_SUB(NOW(6), INTERVAL 72 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 72 DAY), NOW(6), 0),
(@s_rohan,      @c_dbms, DATE_SUB(NOW(6), INTERVAL 64 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 64 DAY), NOW(6), 0),
(@s_sayali,     @c_dbms, DATE_SUB(NOW(6), INTERVAL 51 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 51 DAY), NOW(6), 0),
(@s_omkar,      @c_dbms, DATE_SUB(NOW(6), INTERVAL 41 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 41 DAY), NOW(6), 0),
(@s_sakshi,     @c_dbms, DATE_SUB(NOW(6), INTERVAL 30 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 30 DAY), NOW(6), 0),
(@s_prathamesh, @c_dbms, DATE_SUB(NOW(6), INTERVAL 22 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 22 DAY), NOW(6), 0),
(@s_gauri,      @c_dbms, DATE_SUB(NOW(6), INTERVAL 14 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 14 DAY), NOW(6), 0),
(@s_tejas,      @c_dbms, DATE_SUB(NOW(6), INTERVAL 9 DAY),  'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 9 DAY),  NOW(6), 0),
(@s_rutuja,     @c_dbms, DATE_SUB(NOW(6), INTERVAL 5 DAY),  'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 5 DAY),  NOW(6), 0),
(@s_aditya,     @c_dbms, DATE_SUB(NOW(6), INTERVAL 3 DAY),  'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 3 DAY),  NOW(6), 0),

-- Paid Course 3: GATE CS (INR 499 — leave aarav, omkar, sakshi unenrolled so Paid checkout can be demoed!)
(@s_ananya,     @c_gate, DATE_SUB(NOW(6), INTERVAL 45 DAY), 'ENROLLED', 'pay_rzp_mh_gate01', 'order_mh_gate01', DATE_SUB(NOW(6), INTERVAL 45 DAY), NOW(6), 0),
(@s_rohan,      @c_gate, DATE_SUB(NOW(6), INTERVAL 39 DAY), 'ENROLLED', 'pay_rzp_mh_gate02', 'order_mh_gate02', DATE_SUB(NOW(6), INTERVAL 39 DAY), NOW(6), 0),
(@s_sayali,     @c_gate, DATE_SUB(NOW(6), INTERVAL 29 DAY), 'ENROLLED', 'pay_rzp_mh_gate03', 'order_mh_gate03', DATE_SUB(NOW(6), INTERVAL 29 DAY), NOW(6), 0),
(@s_prathamesh, @c_gate, DATE_SUB(NOW(6), INTERVAL 21 DAY), 'ENROLLED', 'pay_rzp_mh_gate04', 'order_mh_gate04', DATE_SUB(NOW(6), INTERVAL 21 DAY), NOW(6), 0),
(@s_gauri,      @c_gate, DATE_SUB(NOW(6), INTERVAL 12 DAY), 'ENROLLED', 'pay_rzp_mh_gate05', 'order_mh_gate05', DATE_SUB(NOW(6), INTERVAL 12 DAY), NOW(6), 0),
(@s_tejas,      @c_gate, DATE_SUB(NOW(6), INTERVAL 7 DAY),  'ENROLLED', 'pay_rzp_mh_gate06', 'order_mh_gate06', DATE_SUB(NOW(6), INTERVAL 7 DAY),  NOW(6), 0),

-- Private Course 4: MITAOE Placement Batch
(@s_aarav,      @c_place, DATE_SUB(NOW(6), INTERVAL 27 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 27 DAY), NOW(6), 0),
(@s_ananya,     @c_place, DATE_SUB(NOW(6), INTERVAL 26 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 26 DAY), NOW(6), 0),
(@s_rohan,      @c_place, DATE_SUB(NOW(6), INTERVAL 19 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 19 DAY), NOW(6), 0),
(@s_sayali,     @c_place, DATE_SUB(NOW(6), INTERVAL 16 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 16 DAY), NOW(6), 0),
(@s_omkar,      @c_place, DATE_SUB(NOW(6), INTERVAL 10 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 10 DAY), NOW(6), 0),
(@s_sakshi,     @c_place, DATE_SUB(NOW(6), INTERVAL 4 DAY),  'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 4 DAY),  NOW(6), 0),

-- Class 12 HSC Physics (Free — 10 enrolled)
(@s_aarav,      @c_phy12, DATE_SUB(NOW(6), INTERVAL 88 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 88 DAY), NOW(6), 0),
(@s_siddharth,  @c_phy12, DATE_SUB(NOW(6), INTERVAL 61 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 61 DAY), NOW(6), 0),
(@s_tanvi,      @c_phy12, DATE_SUB(NOW(6), INTERVAL 53 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 53 DAY), NOW(6), 0),
(@s_aditya,     @c_phy12, DATE_SUB(NOW(6), INTERVAL 44 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 44 DAY), NOW(6), 0),
(@s_pooja,      @c_phy12, DATE_SUB(NOW(6), INTERVAL 31 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 31 DAY), NOW(6), 0),
(@s_tejas,      @c_phy12, DATE_SUB(NOW(6), INTERVAL 20 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 20 DAY), NOW(6), 0),
(@s_rutuja,     @c_phy12, DATE_SUB(NOW(6), INTERVAL 13 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 13 DAY), NOW(6), 0),
(@s_sakshi,     @c_phy12, DATE_SUB(NOW(6), INTERVAL 8 DAY),  'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 8 DAY),  NOW(6), 0),
(@s_omkar,      @c_phy12, DATE_SUB(NOW(6), INTERVAL 4 DAY),  'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 4 DAY),  NOW(6), 0),
(@s_ananya,     @c_phy12, DATE_SUB(NOW(6), INTERVAL 1 DAY),  'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 1 DAY),  NOW(6), 0),

-- Class 11 HSC Computer Science (Free — 8 enrolled)
(@s_aarav,      @c_cs11, DATE_SUB(NOW(6), INTERVAL 48 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 48 DAY), NOW(6), 0),
(@s_siddharth,  @c_cs11, DATE_SUB(NOW(6), INTERVAL 37 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 37 DAY), NOW(6), 0),
(@s_tanvi,      @c_cs11, DATE_SUB(NOW(6), INTERVAL 24 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 24 DAY), NOW(6), 0),
(@s_aditya,     @c_cs11, DATE_SUB(NOW(6), INTERVAL 17 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 17 DAY), NOW(6), 0),
(@s_pooja,      @c_cs11, DATE_SUB(NOW(6), INTERVAL 12 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 12 DAY), NOW(6), 0),
(@s_tejas,      @c_cs11, DATE_SUB(NOW(6), INTERVAL 7 DAY),  'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 7 DAY),  NOW(6), 0),
(@s_rutuja,     @c_cs11, DATE_SUB(NOW(6), INTERVAL 3 DAY),  'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 3 DAY),  NOW(6), 0),
(@s_gauri,      @c_cs11, DATE_SUB(NOW(6), INTERVAL 1 DAY),  'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 1 DAY),  NOW(6), 0),

-- Paid Course 7: MHT-CET PCM Crash (INR 349 — aarav & siddharth enrolled, others free to demo purchase!)
(@s_aarav,      @c_cet12, DATE_SUB(NOW(6), INTERVAL 23 DAY), 'ENROLLED', 'pay_rzp_mh_cet01', 'order_mh_cet01', DATE_SUB(NOW(6), INTERVAL 23 DAY), NOW(6), 0),
(@s_siddharth,  @c_cet12, DATE_SUB(NOW(6), INTERVAL 19 DAY), 'ENROLLED', 'pay_rzp_mh_cet02', 'order_mh_cet02', DATE_SUB(NOW(6), INTERVAL 19 DAY), NOW(6), 0),
(@s_tanvi,      @c_cet12, DATE_SUB(NOW(6), INTERVAL 14 DAY), 'ENROLLED', 'pay_rzp_mh_cet03', 'order_mh_cet03', DATE_SUB(NOW(6), INTERVAL 14 DAY), NOW(6), 0),
(@s_pooja,      @c_cet12, DATE_SUB(NOW(6), INTERVAL 9 DAY),  'ENROLLED', 'pay_rzp_mh_cet04', 'order_mh_cet04', DATE_SUB(NOW(6), INTERVAL 9 DAY),  NOW(6), 0),
(@s_rutuja,     @c_cet12, DATE_SUB(NOW(6), INTERVAL 2 DAY),  'ENROLLED', 'pay_rzp_mh_cet05', 'order_mh_cet05', DATE_SUB(NOW(6), INTERVAL 2 DAY),  NOW(6), 0),

-- Private Course 8: HSC Board Chemistry & IT Target 95+
(@s_siddharth,  @c_hscpr, DATE_SUB(NOW(6), INTERVAL 36 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 36 DAY), NOW(6), 0),
(@s_tanvi,      @c_hscpr, DATE_SUB(NOW(6), INTERVAL 28 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 28 DAY), NOW(6), 0),
(@s_aditya,     @c_hscpr, DATE_SUB(NOW(6), INTERVAL 15 DAY), 'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 15 DAY), NOW(6), 0),
(@s_pooja,      @c_hscpr, DATE_SUB(NOW(6), INTERVAL 6 DAY),  'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 6 DAY),  NOW(6), 0),
(@s_rutuja,     @c_hscpr, DATE_SUB(NOW(6), INTERVAL 3 DAY),  'ENROLLED', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 3 DAY),  NOW(6), 0);

-- Dynamic yyyy-MM-dd date boundaries for Live / Completed / Upcoming exams
SET @live_start     := DATE_FORMAT(DATE_SUB(CURDATE(), INTERVAL 1 DAY),  '%Y-%m-%d');
SET @live_end       := DATE_FORMAT(DATE_ADD(CURDATE(), INTERVAL 14 DAY), '%Y-%m-%d');
SET @past_start     := DATE_FORMAT(DATE_SUB(CURDATE(), INTERVAL 22 DAY), '%Y-%m-%d');
SET @past_end       := DATE_FORMAT(DATE_SUB(CURDATE(), INTERVAL 18 DAY), '%Y-%m-%d');
SET @upcoming_start := DATE_FORMAT(DATE_ADD(CURDATE(), INTERVAL 5 DAY),  '%Y-%m-%d');
SET @upcoming_end   := DATE_FORMAT(DATE_ADD(CURDATE(), INTERVAL 7 DAY),  '%Y-%m-%d');

-- -----------------------------------------------------------------------------
-- 5. EXAMS (10 exams: 5 LIVE TODAY, 3 COMPLETED, 2 UPCOMING)
-- -----------------------------------------------------------------------------
INSERT INTO exam (course_id, title, description, start_date, start_time, end_date, end_time, instructions, total_marks, created_at, duration, exam_modifier, isactive, version) VALUES
-- E1: LIVE TODAY (Course 1 - DSA SPPU, 10 Qs, 12 marks)
(@c_dsa,   'SPPU SE Computer DSA Live Unit Test 1',
 'Live assessment covering Asymptotic Complexity, Stacks, Queues, Linked Lists, Trees and Graph Traversals (MCQ + Multi-Select).',
 @live_start, '00:00', @live_end, '23:59',
 'Attempt all 10 questions. Questions 9 and 10 support multiple correct selections. Full screen tab monitoring is enabled.',
 12, DATE_SUB(NOW(6), INTERVAL 2 DAY), 45, 'prof_deshmukh', 1, 0),

-- E2: LIVE TODAY (Course 5 - Class 12 HSC Physics, 10 Qs, 12 marks)
(@c_phy12, 'HSC Class 12 Physics – Rotational & Optics Live Test',
 'Maharashtra State Board Class 12 Physics live test covering Rotational Dynamics, Fluid Mechanics, Optics and Dual Nature.',
 @live_start, '00:00', @live_end, '23:59',
 'Read physical constants carefully. Questions 9 and 10 are multi-select questions worth 2 marks each.',
 12, DATE_SUB(NOW(6), INTERVAL 2 DAY), 40, 'prof_joshi', 1, 0),

-- E3: LIVE TODAY (Course 6 - Class 11 HSC Computer Science, 8 Qs, 10 marks)
(@c_cs11,  'Class 11 CS Paper-I: Number Systems & C++ Live Quiz',
 'Class 11 HSC Computer Science assessment covering Binary/Hex conversion, Logic Gates, Operators and C++ Basics.',
 @live_start, '00:00', @live_end, '23:59',
 'Single-choice questions carry 1 mark; multi-select questions carry 2 marks. Submit before timer expiry.',
 10, DATE_SUB(NOW(6), INTERVAL 1 DAY), 35, 'prof_patwardhan', 1, 0),

-- E4: LIVE TODAY (Course 7 - Class 12 MHT-CET PCM Paid, 10 Qs, 12 marks)
(@c_cet12, 'MHT-CET Mathematics & Chemistry Live Speed Drill',
 'CET Cell speed practice covering Calculus, Vectors, Coordinate Geometry, Electrochemistry and Solution Colligative Properties.',
 @live_start, '00:00', @live_end, '23:59',
 'Solve accurately within the 45-minute timer. No negative marking matching MHT-CET pattern.',
 12, DATE_SUB(NOW(6), INTERVAL 2 DAY), 45, 'prof_joshi', 1, 0),

-- E5: LIVE TODAY (Course 4 - MITAOE Private Placement Batch, 8 Qs, 10 marks)
(@c_place, 'Campus Placement CS Core & SQL Screening Test',
 'Pune IT Campus Placement screening covering Java OOP, OS Concurrency, REST/HTTP and SQL Queries.',
 @live_start, '00:00', @live_end, '23:59',
 'Private batch evaluation for shortlisted final-year students. Answer carefully before final submission.',
 10, DATE_SUB(NOW(6), INTERVAL 1 DAY), 30, 'prof_kulkarni', 1, 0),

-- E6: COMPLETED (Course 2 - DBMS SPPU, 8 Qs, 10 marks)
(@c_dbms,  'DBMS Normalization, SQL & ACID Midterm',
 'Completed SPPU TE Computer DBMS midterm evaluating Functional Dependencies, BCNF, Joins and Transaction Isolation.',
 @past_start, '09:00', @past_end, '21:00',
 'Standard SPPU Computer Engineering internal assessment guidelines apply.',
 10, DATE_SUB(NOW(6), INTERVAL 25 DAY), 40, 'prof_kulkarni', 1, 0),

-- E7: COMPLETED (Course 3 - GATE CS Paid, 8 Qs, 10 marks)
(@c_gate,  'GATE CS Architecture: OS Scheduling & Networks',
 'Completed technical evaluation covering Deadlocks, Page Replacement, TCP Congestion Control and Subnetting.',
 @past_start, '10:00', @past_end, '22:00',
 'Paid GATE CS Series Module 1 test.',
 10, DATE_SUB(NOW(6), INTERVAL 24 DAY), 45, 'prof_deshmukh', 1, 0),

-- E8: COMPLETED (Course 8 - HSC Chemistry & IT Private, 8 Qs, 10 marks)
(@c_hscpr, 'HSC Class 12 Electrochemistry & Web Tech Mock',
 'Completed Target 95+ private batch assessment covering Chemistry Kinetics/Cells and HSC IT HTML5/JavaScript.',
 @past_start, '09:00', @past_end, '20:00',
 'Target 95+ HSC Board practice test.',
 10, DATE_SUB(NOW(6), INTERVAL 23 DAY), 35, 'prof_patwardhan', 1, 0),

-- E9: UPCOMING (Course 1 - DSA SPPU, 8 Qs, 10 marks)
(@c_dsa,   'SPPU Unit 4: Trees, AVL & Shortest Path End-Sem',
 'Scheduled comprehensive assessment on AVL Rotations, Heap Sort, Dijkstra Algorithm and Minimum Spanning Trees.',
 @upcoming_start, '10:00', @upcoming_end, '18:00',
 'Exam opens at the scheduled date and time. Revise Dijkstra and Kruskal algorithms beforehand.',
 10, NOW(6), 50, 'prof_deshmukh', 1, 0),

-- E10: UPCOMING (Course 5 - Class 12 HSC Physics, 8 Qs, 10 marks)
(@c_phy12, 'HSC Board Full Syllabus Preliminary Physics Paper',
 'Scheduled full-syllabus Maharashtra HSC Class 12 Physics preliminary mock exam.',
 @upcoming_start, '14:00', @upcoming_end, '20:00',
 'Keep log tables / rough sheets ready for numerical questions.',
 10, NOW(6), 60, 'prof_joshi', 1, 0);

SET @e_dsa_live  := (SELECT exam_id FROM exam WHERE title = 'SPPU SE Computer DSA Live Unit Test 1'                   LIMIT 1);
SET @e_phy_live  := (SELECT exam_id FROM exam WHERE title = 'HSC Class 12 Physics – Rotational & Optics Live Test'     LIMIT 1);
SET @e_cs11_live := (SELECT exam_id FROM exam WHERE title = 'Class 11 CS Paper-I: Number Systems & C++ Live Quiz'      LIMIT 1);
SET @e_cet_live  := (SELECT exam_id FROM exam WHERE title = 'MHT-CET Mathematics & Chemistry Live Speed Drill'         LIMIT 1);
SET @e_plc_live  := (SELECT exam_id FROM exam WHERE title = 'Campus Placement CS Core & SQL Screening Test'            LIMIT 1);
SET @e_dbms_done := (SELECT exam_id FROM exam WHERE title = 'DBMS Normalization, SQL & ACID Midterm'                   LIMIT 1);
SET @e_gate_done := (SELECT exam_id FROM exam WHERE title = 'GATE CS Architecture: OS Scheduling & Networks'           LIMIT 1);
SET @e_hsc_done  := (SELECT exam_id FROM exam WHERE title = 'HSC Class 12 Electrochemistry & Web Tech Mock'            LIMIT 1);
SET @e_dsa_up    := (SELECT exam_id FROM exam WHERE title = 'SPPU Unit 4: Trees, AVL & Shortest Path End-Sem'         LIMIT 1);
SET @e_phy_up    := (SELECT exam_id FROM exam WHERE title = 'HSC Board Full Syllabus Preliminary Physics Paper'        LIMIT 1);

-- -----------------------------------------------------------------------------
-- 6. QUESTIONS, OPTIONS & CORRECT INDICES (0-based; no commas in multiple options)
-- -----------------------------------------------------------------------------

-- === EXAM 1: SPPU SE Computer DSA Live Unit Test 1 (10 Qs, 12 Marks) ===
INSERT INTO question (question, type, marks, ex_id) VALUES ('What is the worst-case time complexity of Binary Search on a sorted array of size n?', 'mcq', 1, @e_dsa_live);
SET @e1_q1 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'O(log n)', @e1_q1), (2, 'O(n)', @e1_q1), (3, 'O(n log n)', @e1_q1), (4, 'O(1)', @e1_q1);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e1_q1, 0);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which data structure works strictly on the LIFO (Last-In First-Out) principle?', 'mcq', 1, @e_dsa_live);
SET @e1_q2 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Queue', @e1_q2), (2, 'Stack', @e1_q2), (3, 'Linked List', @e1_q2), (4, 'Binary Heap', @e1_q2);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e1_q2, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which traversal of a Binary Search Tree yields keys in ascending sorted order?', 'mcq', 1, @e_dsa_live);
SET @e1_q3 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Preorder', @e1_q3), (2, 'Inorder', @e1_q3), (3, 'Postorder', @e1_q3), (4, 'Level Order', @e1_q3);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e1_q3, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('In a circular queue of capacity MAX using array indices, when is the queue full?', 'mcq', 1, @e_dsa_live);
SET @e1_q4 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '(rear + 1) % MAX == front', @e1_q4), (2, 'rear == front', @e1_q4), (3, 'front == -1', @e1_q4), (4, 'rear == MAX', @e1_q4);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e1_q4, 0);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which graph algorithm uses a Queue to find shortest paths in an unweighted graph?', 'mcq', 1, @e_dsa_live);
SET @e1_q5 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Depth-First Search', @e1_q5), (2, 'Breadth-First Search', @e1_q5), (3, 'Prim Algorithm', @e1_q5), (4, 'Bellman-Ford', @e1_q5);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e1_q5, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('What is the average-case time complexity of looking up a key in a well-distributed Hash Table?', 'mcq', 1, @e_dsa_live);
SET @e1_q6 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'O(n)', @e1_q6), (2, 'O(log n)', @e1_q6), (3, 'O(1)', @e1_q6), (4, 'O(n^2)', @e1_q6);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e1_q6, 2);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which sorting algorithm guarantees O(n log n) worst-case time complexity?', 'mcq', 1, @e_dsa_live);
SET @e1_q7 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Quick Sort', @e1_q7), (2, 'Insertion Sort', @e1_q7), (3, 'Merge Sort', @e1_q7), (4, 'Selection Sort', @e1_q7);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e1_q7, 2);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Deleting the first node of a singly linked list with head pointer takes?', 'mcq', 1, @e_dsa_live);
SET @e1_q8 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'O(1) time', @e1_q8), (2, 'O(log n) time', @e1_q8), (3, 'O(n) time', @e1_q8), (4, 'O(n log n) time', @e1_q8);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e1_q8, 0);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL sorting algorithms that are stable by standard implementation:', 'multiple', 2, @e_dsa_live);
SET @e1_q9 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Merge Sort', @e1_q9), (2, 'Insertion Sort', @e1_q9), (3, 'Heap Sort', @e1_q9), (4, 'Selection Sort', @e1_q9);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e1_q9, 0), (@e1_q9, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL valid applications of a Stack data structure:', 'multiple', 2, @e_dsa_live);
SET @e1_q10 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Balanced parentheses checking', @e1_q10), (2, 'Function call recursion frame', @e1_q10), (3, 'CPU Round-Robin queue', @e1_q10), (4, 'BFS shortest path level tracking', @e1_q10);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e1_q10, 0), (@e1_q10, 1);

-- === EXAM 2: HSC Class 12 Physics Live Test (10 Qs, 12 Marks) ===
INSERT INTO question (question, type, marks, ex_id) VALUES ('What is the SI unit of Angular Momentum?', 'mcq', 1, @e_phy_live);
SET @e2_q1 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'kg m^2 s^-1', @e2_q1), (2, 'kg m s^-2', @e2_q1), (3, 'kg m^2 s^-2', @e2_q1), (4, 'N m^-1', @e2_q1);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e2_q1, 0);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Moment of inertia of a uniform solid sphere of mass M and radius R about its diameter is?', 'mcq', 1, @e_phy_live);
SET @e2_q2 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '(1/2) M R^2', @e2_q2), (2, '(2/5) M R^2', @e2_q2), (3, '(2/3) M R^2', @e2_q2), (4, 'M R^2', @e2_q2);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e2_q2, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Excess pressure inside a spherical soap bubble of radius R and surface tension T is?', 'mcq', 1, @e_phy_live);
SET @e2_q3 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'T / R', @e2_q3), (2, '2T / R', @e2_q3), (3, '4T / R', @e2_q3), (4, '8T / R', @e2_q3);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e2_q3, 2);

INSERT INTO question (question, type, marks, ex_id) VALUES ('According to Brewster Law, when reflected light is completely polarized, angle between reflected and refracted rays is?', 'mcq', 1, @e_phy_live);
SET @e2_q4 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '45 degrees', @e2_q4), (2, '60 degrees', @e2_q4), (3, '90 degrees', @e2_q4), (4, '180 degrees', @e2_q4);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e2_q4, 2);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which phenomenon proves the transverse nature of electromagnetic light waves?', 'mcq', 1, @e_phy_live);
SET @e2_q5 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Interference', @e2_q5), (2, 'Diffraction', @e2_q5), (3, 'Polarization', @e2_q5), (4, 'Dispersion', @e2_q5);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e2_q5, 2);

INSERT INTO question (question, type, marks, ex_id) VALUES ('In photoelectric effect, maximum kinetic energy of emitted photoelectrons depends on?', 'mcq', 1, @e_phy_live);
SET @e2_q6 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Frequency of incident light', @e2_q6), (2, 'Intensity of incident light only', @e2_q6), (3, 'Distance of source', @e2_q6), (4, 'Time of exposure', @e2_q6);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e2_q6, 0);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Kirchhoff Second Law (Voltage Law) is a direct consequence of conservation of?', 'mcq', 1, @e_phy_live);
SET @e2_q7 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Electric Charge', @e2_q7), (2, 'Energy', @e2_q7), (3, 'Linear Momentum', @e2_q7), (4, 'Angular Momentum', @e2_q7);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e2_q7, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('A transformer works on the principle of?', 'mcq', 1, @e_phy_live);
SET @e2_q8 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Self Induction only', @e2_q8), (2, 'Mutual Induction', @e2_q8), (3, 'Joule Heating', @e2_q8), (4, 'Electrostatic Shielding', @e2_q8);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e2_q8, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL physical quantities conserved in uniform circular motion:', 'multiple', 2, @e_phy_live);
SET @e2_q9 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Kinetic energy', @e2_q9), (2, 'Speed', @e2_q9), (3, 'Velocity vector', @e2_q9), (4, 'Centripetal acceleration vector', @e2_q9);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e2_q9, 0), (@e2_q9, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL valid properties of Diamagnetic materials (HSC Ch.11):', 'multiple', 2, @e_phy_live);
SET @e2_q10 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Weakly repelled by magnets', @e2_q10), (2, 'Negative magnetic susceptibility', @e2_q10), (3, 'Strongly attracted by magnets', @e2_q10), (4, 'Relative permeability greater than 1000', @e2_q10);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e2_q10, 0), (@e2_q10, 1);

-- === EXAM 3: Class 11 CS Paper-I Live Quiz (8 Qs, 10 Marks) ===
INSERT INTO question (question, type, marks, ex_id) VALUES ('What is the decimal equivalent of binary number (10110) base 2?', 'mcq', 1, @e_cs11_live);
SET @e3_q1 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '18', @e3_q1), (2, '20', @e3_q1), (3, '22', @e3_q1), (4, '24', @e3_q1);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e3_q1, 2);

INSERT INTO question (question, type, marks, ex_id) VALUES ('In hexadecimal number system, letter F represents which decimal value?', 'mcq', 1, @e_cs11_live);
SET @e3_q2 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '14', @e3_q2), (2, '15', @e3_q2), (3, '16', @e3_q2), (4, '17', @e3_q2);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e3_q2, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which logic gate outputs HIGH (1) only when both inputs are DIFFERENT?', 'mcq', 1, @e_cs11_live);
SET @e3_q3 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'AND gate', @e3_q3), (2, 'OR gate', @e3_q3), (3, 'XOR gate', @e3_q3), (4, 'NAND gate', @e3_q3);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e3_q3, 2);

INSERT INTO question (question, type, marks, ex_id) VALUES ('In C++, which operator is used to access the memory address of a variable?', 'mcq', 1, @e_cs11_live);
SET @e3_q4 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '*', @e3_q4), (2, '&', @e3_q4), (3, '->', @e3_q4), (4, '::', @e3_q4);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e3_q4, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('How many bits make up 1 Kilobyte (KB) in standard binary memory notation?', 'mcq', 1, @e_cs11_live);
SET @e3_q5 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '1024 bits', @e3_q5), (2, '4096 bits', @e3_q5), (3, '8192 bits', @e3_q5), (4, '1000 bits', @e3_q5);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e3_q5, 2);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which C++ loop is guaranteed to execute at least once even if its condition is false?', 'mcq', 1, @e_cs11_live);
SET @e3_q6 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'for loop', @e3_q6), (2, 'while loop', @e3_q6), (3, 'do-while loop', @e3_q6), (4, 'range loop', @e3_q6);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e3_q6, 2);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL Universal Logic Gates (any Boolean function can be built using only this gate):', 'multiple', 2, @e_cs11_live);
SET @e3_q7 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'NAND gate', @e3_q7), (2, 'NOR gate', @e3_q7), (3, 'XOR gate', @e3_q7), (4, 'AND gate', @e3_q7);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e3_q7, 0), (@e3_q7, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL valid C++ Object-Oriented Programming concepts:', 'multiple', 2, @e_cs11_live);
SET @e3_q8 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Encapsulation', @e3_q8), (2, 'Polymorphism', @e3_q8), (3, 'Compilation Leakage', @e3_q8), (4, 'Register Paging', @e3_q8);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e3_q8, 0), (@e3_q8, 1);

-- === EXAM 4: MHT-CET Mathematics & Chemistry Live Drill (10 Qs, 12 Marks) ===
INSERT INTO question (question, type, marks, ex_id) VALUES ('What is the derivative d/dx of sin(3x) with respect to x?', 'mcq', 1, @e_cet_live);
SET @e4_q1 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '3 cos(3x)', @e4_q1), (2, '-3 cos(3x)', @e4_q1), (3, 'cos(3x)', @e4_q1), (4, 'sin(3x)/3', @e4_q1);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e4_q1, 0);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Evaluate definite integral from 0 to pi/2 of cos(x) dx:', 'mcq', 1, @e_cet_live);
SET @e4_q2 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '0', @e4_q2), (2, '1', @e4_q2), (3, '-1', @e4_q2), (4, '2', @e4_q2);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e4_q2, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('If vectors a and b are perpendicular to each other, what is a dot b (a . b)?', 'mcq', 1, @e_cet_live);
SET @e4_q3 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '0', @e4_q3), (2, '1', @e4_q3), (3, '|a||b|', @e4_q3), (4, '-1', @e4_q3);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e4_q3, 0);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Probability of getting a sum of 7 when throwing two fair six-sided dice is?', 'mcq', 1, @e_cet_live);
SET @e4_q4 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '1/12', @e4_q4), (2, '1/6', @e4_q4), (3, '1/9', @e4_q4), (4, '5/36', @e4_q4);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e4_q4, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('What is the hybridization of the central Carbon atom in Methane (CH4)?', 'mcq', 1, @e_cet_live);
SET @e4_q5 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'sp', @e4_q5), (2, 'sp2', @e4_q5), (3, 'sp3', @e4_q5), (4, 'dsp2', @e4_q5);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e4_q5, 2);

INSERT INTO question (question, type, marks, ex_id) VALUES ('What is the pH of a neutral pure aqueous solution at 298 K (25 C)?', 'mcq', 1, @e_cet_live);
SET @e4_q6 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '0', @e4_q6), (2, '5', @e4_q6), (3, '7', @e4_q6), (4, '14', @e4_q6);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e4_q6, 2);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Unit of rate constant k for a First-Order chemical reaction is?', 'mcq', 1, @e_cet_live);
SET @e4_q7 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'mol L^-1 s^-1', @e4_q7), (2, 's^-1', @e4_q7), (3, 'L mol^-1 s^-1', @e4_q7), (4, 'L^2 mol^-2 s^-1', @e4_q7);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e4_q7, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('How many total atoms are present per unit cell in a Body-Centred Cubic (BCC) crystal?', 'mcq', 1, @e_cet_live);
SET @e4_q8 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '1', @e4_q8), (2, '2', @e4_q8), (3, '4', @e4_q8), (4, '6', @e4_q8);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e4_q8, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL Colligative Properties of dilute solutions (depend only on solute particle count):', 'multiple', 2, @e_cet_live);
SET @e4_q9 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Elevation of boiling point', @e4_q9), (2, 'Osmotic pressure', @e4_q9), (3, 'Refractive index', @e4_q9), (4, 'Density of pure solvent', @e4_q9);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e4_q9, 0), (@e4_q9, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL functions whose derivative equals e^x or a multiple of sin/cos:', 'multiple', 2, @e_cet_live);
SET @e4_q10 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'd/dx(e^x) equals e^x', @e4_q10), (2, 'd/dx(cos x) equals -sin x', @e4_q10), (3, 'd/dx(x^2) equals x', @e4_q10), (4, 'd/dx(ln x) equals x^2', @e4_q10);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e4_q10, 0), (@e4_q10, 1);

-- === EXAM 5: Campus Placement CS Core & SQL Screening Test (8 Qs, 10 Marks) ===
INSERT INTO question (question, type, marks, ex_id) VALUES ('Which HTTP method is designed to be safe and idempotent for fetching resources?', 'mcq', 1, @e_plc_live);
SET @e5_q1 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'POST', @e5_q1), (2, 'GET', @e5_q1), (3, 'PATCH', @e5_q1), (4, 'CONNECT', @e5_q1);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e5_q1, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('In Java, which keyword prevents a method from being overridden in a subclass?', 'mcq', 1, @e_plc_live);
SET @e5_q2 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'static', @e5_q2), (2, 'final', @e5_q2), (3, 'abstract', @e5_q2), (4, 'volatile', @e5_q2);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e5_q2, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which SQL clause filters aggregated groups formed by GROUP BY?', 'mcq', 1, @e_plc_live);
SET @e5_q3 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'WHERE', @e5_q3), (2, 'HAVING', @e5_q3), (3, 'ORDER BY', @e5_q3), (4, 'DISTINCT', @e5_q3);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e5_q3, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which TCP port is used by default for HTTPS encrypted web traffic?', 'mcq', 1, @e_plc_live);
SET @e5_q4 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '22', @e5_q4), (2, '80', @e5_q4), (3, '443', @e5_q4), (4, '3306', @e5_q4);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e5_q4, 2);

INSERT INTO question (question, type, marks, ex_id) VALUES ('What is the purpose of a Primary Key index in InnoDB MySQL?', 'mcq', 1, @e_plc_live);
SET @e5_q5 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Allows NULL values', @e5_q5), (2, 'Uniquely identifies each row', @e5_q5), (3, 'Disables foreign keys', @e5_q5), (4, 'Compresses logs only', @e5_q5);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e5_q5, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which OS scheduling algorithm may suffer from starvation of long processes?', 'mcq', 1, @e_plc_live);
SET @e5_q6 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'First-Come First-Served', @e5_q6), (2, 'Shortest Job First', @e5_q6), (3, 'Round Robin', @e5_q6), (4, 'FIFO', @e5_q6);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e5_q6, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL HTTP status codes indicating client or server failure:', 'multiple', 2, @e_plc_live);
SET @e5_q7 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '403 Forbidden', @e5_q7), (2, '500 Internal Server Error', @e5_q7), (3, '200 OK', @e5_q7), (4, '201 Created', @e5_q7);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e5_q7, 0), (@e5_q7, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL necessary Coffman conditions for a Deadlock:', 'multiple', 2, @e_plc_live);
SET @e5_q8 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Mutual Exclusion', @e5_q8), (2, 'Circular Wait', @e5_q8), (3, 'Preemptive Scheduling', @e5_q8), (4, 'Lock-Free Queuing', @e5_q8);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e5_q8, 0), (@e5_q8, 1);

-- === EXAM 6: DBMS Normalization, SQL & ACID Midterm [COMPLETED] (8 Qs, 10 Marks) ===
INSERT INTO question (question, type, marks, ex_id) VALUES ('Which Normal Form eliminates partial functional dependencies on composite keys?', 'mcq', 1, @e_dbms_done);
SET @e6_q1 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '1NF', @e6_q1), (2, '2NF', @e6_q1), (3, '3NF', @e6_q1), (4, '4NF', @e6_q1);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e6_q1, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which Normal Form removes transitive dependencies among non-prime attributes?', 'mcq', 1, @e_dbms_done);
SET @e6_q2 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '1NF', @e6_q2), (2, '2NF', @e6_q2), (3, '3NF', @e6_q2), (4, 'UNF', @e6_q2);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e6_q2, 2);

INSERT INTO question (question, type, marks, ex_id) VALUES ('In ACID properties, what does Atomicity guarantee?', 'mcq', 1, @e_dbms_done);
SET @e6_q3 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'All operations complete or none apply', @e6_q3), (2, 'Rows stay sorted on disk', @e6_q3), (3, 'Queries run without locks', @e6_q3), (4, 'Only admins run INSERT', @e6_q3);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e6_q3, 0);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which SQL JOIN returns all rows from the left table and matched rows from the right table?', 'mcq', 1, @e_dbms_done);
SET @e6_q4 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'INNER JOIN', @e6_q4), (2, 'LEFT JOIN', @e6_q4), (3, 'CROSS JOIN', @e6_q4), (4, 'SELF JOIN only', @e6_q4);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e6_q4, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which balanced tree structure is most commonly used for database disk indexes in MySQL InnoDB?', 'mcq', 1, @e_dbms_done);
SET @e6_q5 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'AVL Tree', @e6_q5), (2, 'B+ Tree', @e6_q5), (3, 'Trie', @e6_q5), (4, 'Binary Heap', @e6_q5);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e6_q5, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('A Foreign Key references which constraint column of a parent table?', 'mcq', 1, @e_dbms_done);
SET @e6_q6 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'PRIMARY KEY or UNIQUE key', @e6_q6), (2, 'TEXT column', @e6_q6), (3, 'Any nullable string', @e6_q6), (4, 'Trigger body', @e6_q6);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e6_q6, 0);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL valid SQL Data Manipulation Language (DML) commands:', 'multiple', 2, @e_dbms_done);
SET @e6_q7 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'INSERT', @e6_q7), (2, 'UPDATE', @e6_q7), (3, 'DROP TABLE', @e6_q7), (4, 'ALTER TABLE', @e6_q7);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e6_q7, 0), (@e6_q7, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL true statements about Boyce-Codd Normal Form (BCNF):', 'multiple', 2, @e_dbms_done);
SET @e6_q8 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Every determinant is a superkey', @e6_q8), (2, 'Stricter than 3NF', @e6_q8), (3, 'Allows partial dependencies', @e6_q8), (4, 'Only supports single-column tables', @e6_q8);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e6_q8, 0), (@e6_q8, 1);

-- === EXAM 7: GATE CS Architecture: OS Scheduling & Networks [COMPLETED] (8 Qs, 10 Marks) ===
INSERT INTO question (question, type, marks, ex_id) VALUES ('Belady Anomaly occurs in which page replacement algorithm?', 'mcq', 1, @e_gate_done);
SET @e7_q1 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'LRU', @e7_q1), (2, 'Optimal', @e7_q1), (3, 'FIFO', @e7_q1), (4, 'LFU', @e7_q1);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e7_q1, 2);

INSERT INTO question (question, type, marks, ex_id) VALUES ('How many usable host IPv4 addresses exist in a /26 subnet?', 'mcq', 1, @e_gate_done);
SET @e7_q2 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '30', @e7_q2), (2, '62', @e7_q2), (3, '64', @e7_q2), (4, '126', @e7_q2);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e7_q2, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which protocol translates an IPv4 address into a MAC hardware address on a LAN?', 'mcq', 1, @e_gate_done);
SET @e7_q3 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'DNS', @e7_q3), (2, 'ARP', @e7_q3), (3, 'ICMP', @e7_q3), (4, 'BGP', @e7_q3);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e7_q3, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Thrashing in an operating system happens when?', 'mcq', 1, @e_gate_done);
SET @e7_q4 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'CPU spends more time paging than executing', @e7_q4), (2, 'Disk cache reaches 100%', @e7_q4), (3, 'No processes are ready', @e7_q4), (4, 'Interrupts are disabled', @e7_q4);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e7_q4, 0);

INSERT INTO question (question, type, marks, ex_id) VALUES ('How many messages are exchanged during the standard TCP connection setup?', 'mcq', 1, @e_gate_done);
SET @e7_q5 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '2-way handshake', @e7_q5), (2, '3-way handshake', @e7_q5), (3, '4-way handshake', @e7_q5), (4, '1-way SYN', @e7_q5);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e7_q5, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which data structure does Banker Algorithm maintain to check safe state?', 'mcq', 1, @e_gate_done);
SET @e7_q6 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Need and Available Matrices', @e7_q6), (2, 'Hash Ring', @e7_q6), (3, 'Red-Black Tree', @e7_q6), (4, 'Routing Table', @e7_q6);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e7_q6, 0);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL protocols operating at the OSI Application Layer:', 'multiple', 2, @e_gate_done);
SET @e7_q7 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'HTTP', @e7_q7), (2, 'SMTP', @e7_q7), (3, 'TCP', @e7_q7), (4, 'Ethernet', @e7_q7);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e7_q7, 0), (@e7_q7, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL shared resources among threads belonging to the same process:', 'multiple', 2, @e_gate_done);
SET @e7_q8 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Heap memory', @e7_q8), (2, 'Global variables', @e7_q8), (3, 'Private thread stack', @e7_q8), (4, 'Program Counter register', @e7_q8);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e7_q8, 0), (@e7_q8, 1);

-- === EXAM 8: HSC Class 12 Electrochemistry & Web Tech Mock [COMPLETED] (8 Qs, 10 Marks) ===
INSERT INTO question (question, type, marks, ex_id) VALUES ('In a galvanic cell, oxidation always occurs at which electrode?', 'mcq', 1, @e_hsc_done);
SET @e8_q1 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Anode', @e8_q1), (2, 'Cathode', @e8_q1), (3, 'Salt Bridge', @e8_q1), (4, 'Reference Wire', @e8_q1);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e8_q1, 0);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Half-life t(1/2) of a First-Order reaction equals?', 'mcq', 1, @e_hsc_done);
SET @e8_q2 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '0.693 / k', @e8_q2), (2, '[A]0 / 2k', @e8_q2), (3, '1 / (k [A]0)', @e8_q2), (4, '2.303 / k', @e8_q2);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e8_q2, 0);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Coordination number of Platinum in complex [Pt(NH3)2Cl2] is?', 'mcq', 1, @e_hsc_done);
SET @e8_q3 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '2', @e8_q3), (2, '4', @e8_q3), (3, '6', @e8_q3), (4, '8', @e8_q3);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e8_q3, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which HTML5 semantic tag defines the top navigation block of a web page?', 'mcq', 1, @e_hsc_done);
SET @e8_q4 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '<nav>', @e8_q4), (2, '<footer>', @e8_q4), (3, '<aside>', @e8_q4), (4, '<table>', @e8_q4);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e8_q4, 0);

INSERT INTO question (question, type, marks, ex_id) VALUES ('In CSS, which property controls spacing between border and inner element content?', 'mcq', 1, @e_hsc_done);
SET @e8_q5 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'margin', @e8_q5), (2, 'padding', @e8_q5), (3, 'outline', @e8_q5), (4, 'z-index', @e8_q5);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e8_q5, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('In JavaScript, which method converts a JSON string into a JS object?', 'mcq', 1, @e_hsc_done);
SET @e8_q6 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'JSON.stringify()', @e8_q6), (2, 'JSON.parse()', @e8_q6), (3, 'Object.freeze()', @e8_q6), (4, 'Array.map()', @e8_q6);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e8_q6, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL valid HTML5 <input> types supported by modern browsers:', 'multiple', 2, @e_hsc_done);
SET @e8_q7 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'email', @e8_q7), (2, 'date', @e8_q7), (3, 'marquee', @e8_q7), (4, 'blink', @e8_q7);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e8_q7, 0), (@e8_q7, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL factors that increase the rate of a chemical reaction:', 'multiple', 2, @e_hsc_done);
SET @e8_q8 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Adding a positive catalyst', @e8_q8), (2, 'Increasing temperature', @e8_q8), (3, 'Decreasing reactant concentration', @e8_q8), (4, 'Removing solvent completely', @e8_q8);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e8_q8, 0), (@e8_q8, 1);

-- === EXAM 9: Upcoming SPPU Unit 4 DSA (8 Qs, 10 Marks) ===
INSERT INTO question (question, type, marks, ex_id) VALUES ('Maximum height difference allowed between left and right subtrees in an AVL tree is?', 'mcq', 1, @e_dsa_up);
SET @e9_q1 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, '0', @e9_q1), (2, '1', @e9_q1), (3, '2', @e9_q1), (4, 'log n', @e9_q1);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e9_q1, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which algorithm finds Minimum Spanning Tree by repeatedly picking lightest safe edge globally?', 'mcq', 1, @e_dsa_up);
SET @e9_q2 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Kruskal Algorithm', @e9_q2), (2, 'Dijkstra Algorithm', @e9_q2), (3, 'Floyd-Warshall', @e9_q2), (4, 'Topological Sort', @e9_q2);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e9_q2, 0);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Time complexity of Heap Sort on n elements in the worst case is?', 'mcq', 1, @e_dsa_up);
SET @e9_q3 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'O(n)', @e9_q3), (2, 'O(n log n)', @e9_q3), (3, 'O(n^2)', @e9_q3), (4, 'O(log n)', @e9_q3);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e9_q3, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Dijkstra shortest path algorithm fails when the graph contains?', 'mcq', 1, @e_dsa_up);
SET @e9_q4 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Undirected edges', @e9_q4), (2, 'Negative weight edges', @e9_q4), (3, 'Self loops of positive weight', @e9_q4), (4, 'Disconnected vertices', @e9_q4);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e9_q4, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('How many edges does a Spanning Tree of an undirected connected graph with V vertices have?', 'mcq', 1, @e_dsa_up);
SET @e9_q5 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'V', @e9_q5), (2, 'V - 1', @e9_q5), (3, 'V + 1', @e9_q5), (4, '2V', @e9_q5);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e9_q5, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which rotation fixes a Left-Right (LR) imbalance in an AVL tree?', 'mcq', 1, @e_dsa_up);
SET @e9_q6 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Single Right rotation', @e9_q6), (2, 'Left then Right double rotation', @e9_q6), (3, 'Single Left rotation', @e9_q6), (4, 'No rotation needed', @e9_q6);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e9_q6, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL Greedy Graph Algorithms from below:', 'multiple', 2, @e_dsa_up);
SET @e9_q7 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Prim MST Algorithm', @e9_q7), (2, 'Kruskal MST Algorithm', @e9_q7), (3, 'Floyd-Warshall DP', @e9_q7), (4, '0-1 Knapsack DP', @e9_q7);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e9_q7, 0), (@e9_q7, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL operations supported in O(log n) worst-case time by a Binary Max Heap:', 'multiple', 2, @e_dsa_up);
SET @e9_q8 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Insert element', @e9_q8), (2, 'Extract max element', @e9_q8), (3, 'Arbitrary search by value', @e9_q8), (4, 'Print sorted order', @e9_q8);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e9_q8, 0), (@e9_q8, 1);

-- === EXAM 10: Upcoming HSC Preliminary Physics Paper (8 Qs, 10 Marks) ===
INSERT INTO question (question, type, marks, ex_id) VALUES ('SI unit of Coefficient of Viscosity is?', 'mcq', 1, @e_phy_up);
SET @e10_q1 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'N s m^-2', @e10_q1), (2, 'N m^-1', @e10_q1), (3, 'kg m s^-1', @e10_q1), (4, 'J s', @e10_q1);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e10_q1, 0);

INSERT INTO question (question, type, marks, ex_id) VALUES ('At absolute zero temperature (0 K), an intrinsic semiconductor behaves like a?', 'mcq', 1, @e_phy_up);
SET @e10_q2 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Superconductor', @e10_q2), (2, 'Perfect Insulator', @e10_q2), (3, 'Good Conductor', @e10_q2), (4, 'P-type diode', @e10_q2);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e10_q2, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('de Broglie wavelength lambda associated with a particle of momentum p is?', 'mcq', 1, @e_phy_up);
SET @e10_q3 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'h p', @e10_q3), (2, 'h / p', @e10_q3), (3, 'p / h', @e10_q3), (4, 'h c / p', @e10_q3);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e10_q3, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Which logic gate acts as a NOT gate when both its inputs are tied together?', 'mcq', 1, @e_phy_up);
SET @e10_q4 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'AND gate', @e10_q4), (2, 'NAND gate', @e10_q4), (3, 'OR gate', @e10_q4), (4, 'XOR gate', @e10_q4);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e10_q4, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('In Young Double Slit Experiment, fringe width is directly proportional to?', 'mcq', 1, @e_phy_up);
SET @e10_q5 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Slit separation d', @e10_q5), (2, 'Wavelength lambda', @e10_q5), (3, 'Square of amplitude', @e10_q5), (4, 'Frequency', @e10_q5);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e10_q5, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('RMS speed of gas molecules at absolute temperature T is proportional to?', 'mcq', 1, @e_phy_up);
SET @e10_q6 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'T', @e10_q6), (2, 'sqrt(T)', @e10_q6), (3, 'T^2', @e10_q6), (4, '1 / T', @e10_q6);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e10_q6, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL valid laws of Thermodynamics covered in HSC Class 12:', 'multiple', 2, @e_phy_up);
SET @e10_q7 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Zeroth Law thermal equilibrium', @e10_q7), (2, 'First Law energy conservation', @e10_q7), (3, 'Ohm resistance law', @e10_q7), (4, 'Snell law of refraction', @e10_q7);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e10_q7, 0), (@e10_q7, 1);

INSERT INTO question (question, type, marks, ex_id) VALUES ('Select ALL correct statements regarding a Step-Up Transformer:', 'multiple', 2, @e_phy_up);
SET @e10_q8 := LAST_INSERT_ID();
INSERT INTO exam_option (option_number, available_option, qid) VALUES (1, 'Secondary turns exceed primary turns', @e10_q8), (2, 'Output voltage exceeds input voltage', @e10_q8), (3, 'Steps up DC battery voltage', @e10_q8), (4, 'Creates extra total power', @e10_q8);
INSERT INTO question_correct_options (question_que_id, correct_option_index) VALUES (@e10_q8, 0), (@e10_q8, 1);

-- -----------------------------------------------------------------------------
-- 7. RESULTS (38 attempts across 90 days; live exams unattempted by demo students)
--    NOTE: aarav_shinde leaves E1 (DSA Live), E2 (HSC Physics Live), E3 (Class 11 CS Live)
--    UNATTEMPTED so you can click Start Exam live in presentation!
-- -----------------------------------------------------------------------------

-- Build exact JSON answer payloads matching question IDs so ExamResult view works cleanly
SET @ans_e6_full := JSON_OBJECT(
    CAST(@e6_q1 AS CHAR), '2NF',
    CAST(@e6_q2 AS CHAR), '3NF',
    CAST(@e6_q3 AS CHAR), 'All operations complete or none apply',
    CAST(@e6_q4 AS CHAR), 'LEFT JOIN',
    CAST(@e6_q5 AS CHAR), 'B+ Tree',
    CAST(@e6_q6 AS CHAR), 'PRIMARY KEY or UNIQUE key',
    CAST(@e6_q7 AS CHAR), 'INSERT, UPDATE',
    CAST(@e6_q8 AS CHAR), 'Every determinant is a superkey, Stricter than 3NF'
);
SET @ans_e6_9 := JSON_OBJECT(
    CAST(@e6_q1 AS CHAR), '2NF',
    CAST(@e6_q2 AS CHAR), '3NF',
    CAST(@e6_q3 AS CHAR), 'All operations complete or none apply',
    CAST(@e6_q4 AS CHAR), 'INNER JOIN',
    CAST(@e6_q5 AS CHAR), 'B+ Tree',
    CAST(@e6_q6 AS CHAR), 'PRIMARY KEY or UNIQUE key',
    CAST(@e6_q7 AS CHAR), 'INSERT, UPDATE',
    CAST(@e6_q8 AS CHAR), 'Every determinant is a superkey, Stricter than 3NF'
);
SET @ans_e6_7 := JSON_OBJECT(
    CAST(@e6_q1 AS CHAR), '2NF',
    CAST(@e6_q2 AS CHAR), '3NF',
    CAST(@e6_q3 AS CHAR), 'Rows stay sorted on disk',
    CAST(@e6_q4 AS CHAR), 'LEFT JOIN',
    CAST(@e6_q5 AS CHAR), 'AVL Tree',
    CAST(@e6_q6 AS CHAR), 'PRIMARY KEY or UNIQUE key',
    CAST(@e6_q7 AS CHAR), 'INSERT, UPDATE',
    CAST(@e6_q8 AS CHAR), 'Every determinant is a superkey'
);
SET @ans_e6_5 := JSON_OBJECT(
    CAST(@e6_q1 AS CHAR), '1NF',
    CAST(@e6_q2 AS CHAR), '3NF',
    CAST(@e6_q3 AS CHAR), 'All operations complete or none apply',
    CAST(@e6_q4 AS CHAR), 'CROSS JOIN',
    CAST(@e6_q5 AS CHAR), 'B+ Tree',
    CAST(@e6_q6 AS CHAR), 'TEXT column',
    CAST(@e6_q7 AS CHAR), 'INSERT, UPDATE',
    CAST(@e6_q8 AS CHAR), 'Only supports single-column tables'
);

-- Exam 6 (DBMS Completed - 9 attempts, great for Leaderboard & ExamResults!)
INSERT INTO result (answers, attempt_date, feedback, passed, score, time_taken, user_rank, exam_exam_id, user_id) VALUES
(@ans_e6_full, DATE_SUB(NOW(6), INTERVAL 20 DAY), 'Excellent command over BCNF and SQL joins.', 1, 10.0,  780,  1, @e_dbms_done, @s_ananya),
(@ans_e6_9,    DATE_SUB(NOW(6), INTERVAL 20 DAY), 'Strong normalization concepts; revise join types.', 1, 9.0, 910,  2, @e_dbms_done, @s_aarav),
(@ans_e6_9,    DATE_SUB(NOW(6), INTERVAL 19 DAY), 'Good speed and accurate transaction concepts.', 1, 9.0, 1040, 3, @e_dbms_done, @s_rohan),
(@ans_e6_7,    DATE_SUB(NOW(6), INTERVAL 19 DAY), 'Good work on SQL DML commands.', 1, 7.0, 1180, 4, @e_dbms_done, @s_sayali),
(@ans_e6_7,    DATE_SUB(NOW(6), INTERVAL 18 DAY), NULL, 1, 7.0, 1320, 5, @e_dbms_done, @s_prathamesh),
(@ans_e6_7,    DATE_SUB(NOW(6), INTERVAL 18 DAY), NULL, 1, 7.0, 1490, 6, @e_dbms_done, @s_gauri),
(@ans_e6_5,    DATE_SUB(NOW(6), INTERVAL 18 DAY), 'Needs revision on 2NF vs 3NF and Foreign Keys.', 0, 5.0, 1620, 7, @e_dbms_done, @s_omkar),
(@ans_e6_5,    DATE_SUB(NOW(6), INTERVAL 17 DAY), 'Review normalization definitions carefully.', 0, 5.0, 1790, 8, @e_dbms_done, @s_sakshi),
(@ans_e6_9,    DATE_SUB(NOW(6), INTERVAL 5 DAY),  'Late practice review attempt scored high.', 1, 9.0, 960,  9, @e_dbms_done, @s_tejas);

-- Exam 7 (GATE CS Completed - 6 attempts)
SET @ans_e7_full := JSON_OBJECT(
    CAST(@e7_q1 AS CHAR), 'FIFO',
    CAST(@e7_q2 AS CHAR), '62',
    CAST(@e7_q3 AS CHAR), 'ARP',
    CAST(@e7_q4 AS CHAR), 'CPU spends more time paging than executing',
    CAST(@e7_q5 AS CHAR), '3-way handshake',
    CAST(@e7_q6 AS CHAR), 'Need and Available Matrices',
    CAST(@e7_q7 AS CHAR), 'HTTP, SMTP',
    CAST(@e7_q8 AS CHAR), 'Heap memory, Global variables'
);
SET @ans_e7_8 := JSON_OBJECT(
    CAST(@e7_q1 AS CHAR), 'LRU',
    CAST(@e7_q2 AS CHAR), '62',
    CAST(@e7_q3 AS CHAR), 'ARP',
    CAST(@e7_q4 AS CHAR), 'CPU spends more time paging than executing',
    CAST(@e7_q5 AS CHAR), '3-way handshake',
    CAST(@e7_q6 AS CHAR), 'Need and Available Matrices',
    CAST(@e7_q7 AS CHAR), 'HTTP, SMTP',
    CAST(@e7_q8 AS CHAR), 'Heap memory'
);
INSERT INTO result (answers, attempt_date, feedback, passed, score, time_taken, user_rank, exam_exam_id, user_id) VALUES
(@ans_e7_full, DATE_SUB(NOW(6), INTERVAL 19 DAY), 'GATE-ready accuracy on OS & Networking!', 1, 10.0, 1150, 1, @e_gate_done, @s_rohan),
(@ans_e7_8,    DATE_SUB(NOW(6), INTERVAL 18 DAY), 'Great score on IPv4 subnetting.', 1, 8.0, 1340, 2, @e_gate_done, @s_ananya),
(@ans_e7_8,    DATE_SUB(NOW(6), INTERVAL 12 DAY), NULL, 1, 8.0, 1480, 3, @e_gate_done, @s_sayali),
(@ans_e7_8,    DATE_SUB(NOW(6), INTERVAL 9 DAY),  NULL, 1, 7.0, 1610, 4, @e_gate_done, @s_prathamesh),
(@ans_e7_full, DATE_SUB(NOW(6), INTERVAL 6 DAY),  'Very clean multi-select accuracy.', 1, 9.0, 1290, 5, @e_gate_done, @s_gauri),
(@ans_e7_8,    DATE_SUB(NOW(6), INTERVAL 2 DAY),  'Review page replacement edge cases.', 0, 5.0, 1890, 6, @e_gate_done, @s_tejas);

-- Exam 8 (HSC Chemistry & IT Completed - 5 attempts)
SET @ans_e8_full := JSON_OBJECT(
    CAST(@e8_q1 AS CHAR), 'Anode',
    CAST(@e8_q2 AS CHAR), '0.693 / k',
    CAST(@e8_q3 AS CHAR), '4',
    CAST(@e8_q4 AS CHAR), '<nav>',
    CAST(@e8_q5 AS CHAR), 'padding',
    CAST(@e8_q6 AS CHAR), 'JSON.parse()',
    CAST(@e8_q7 AS CHAR), 'email, date',
    CAST(@e8_q8 AS CHAR), 'Adding a positive catalyst, Increasing temperature'
);
INSERT INTO result (answers, attempt_date, feedback, passed, score, time_taken, user_rank, exam_exam_id, user_id) VALUES
(@ans_e8_full, DATE_SUB(NOW(6), INTERVAL 18 DAY), 'Target 95+ distinction performance!', 1, 10.0, 840,  1, @e_hsc_done, @s_tanvi),
(@ans_e8_full, DATE_SUB(NOW(6), INTERVAL 15 DAY), 'Very strong HSC Board preparation.', 1, 9.0,  960,  2, @e_hsc_done, @s_siddharth),
(@ans_e8_full, DATE_SUB(NOW(6), INTERVAL 11 DAY), NULL, 1, 8.0,  1120, 3, @e_hsc_done, @s_pooja),
(@ans_e8_full, DATE_SUB(NOW(6), INTERVAL 8 DAY),  NULL, 1, 7.0,  1250, 4, @e_hsc_done, @s_aditya),
(@ans_e8_full, DATE_SUB(NOW(6), INTERVAL 4 DAY),  'Consistent accuracy in Electrochemistry.', 1, 8.0,  1090, 5, @e_hsc_done, @s_rutuja);

-- Live Exam 1 (DSA Live): seeded for 6 peers (NOT aarav or ananya so they can take it LIVE!)
SET @ans_e1_sample := JSON_OBJECT(
    CAST(@e1_q1 AS CHAR), 'O(log n)',
    CAST(@e1_q2 AS CHAR), 'Stack',
    CAST(@e1_q3 AS CHAR), 'Inorder',
    CAST(@e1_q4 AS CHAR), '(rear + 1) % MAX == front',
    CAST(@e1_q5 AS CHAR), 'Breadth-First Search',
    CAST(@e1_q6 AS CHAR), 'O(1)',
    CAST(@e1_q7 AS CHAR), 'Merge Sort',
    CAST(@e1_q8 AS CHAR), 'O(1)',
    CAST(@e1_q9 AS CHAR), 'Merge Sort, Insertion Sort',
    CAST(@e1_q10 AS CHAR), 'Balanced parentheses checking, Function call recursion frame'
);
INSERT INTO result (answers, attempt_date, feedback, passed, score, time_taken, user_rank, exam_exam_id, user_id) VALUES
(@ans_e1_sample, DATE_SUB(NOW(6), INTERVAL 1 DAY),  'Top rank in DSA Live Unit Test.', 1, 12.0, 1020, 1, @e_dsa_live, @s_rohan),
(@ans_e1_sample, DATE_SUB(NOW(6), INTERVAL 1 DAY),  'Solid performance across graph & hash topics.', 1, 11.0, 1240, 2, @e_dsa_live, @s_sayali),
(@ans_e1_sample, DATE_SUB(NOW(6), INTERVAL 16 HOUR), NULL, 1, 10.0, 1380, 3, @e_dsa_live, @s_prathamesh),
(@ans_e1_sample, DATE_SUB(NOW(6), INTERVAL 12 HOUR), NULL, 1, 9.0,  1560, 4, @e_dsa_live, @s_gauri),
(@ans_e1_sample, DATE_SUB(NOW(6), INTERVAL 6 HOUR),  'Practice Merge Sort vs Quick Sort worst case.', 1, 8.0,  1740, 5, @e_dsa_live, @s_omkar),
(@ans_e1_sample, DATE_SUB(NOW(6), INTERVAL 3 HOUR),  'Review circular queue full condition.', 0, 5.0,  1980, 6, @e_dsa_live, @s_sakshi);

-- Live Exam 2 (HSC Physics Live): seeded for 5 students (leave aarav, ananya, omkar ready to take LIVE!)
SET @ans_e2_sample := JSON_OBJECT(
    CAST(@e2_q1 AS CHAR), 'kg m^2 s^-1',
    CAST(@e2_q2 AS CHAR), '(2/5) M R^2',
    CAST(@e2_q3 AS CHAR), '4T / R',
    CAST(@e2_q4 AS CHAR), '90 degrees',
    CAST(@e2_q5 AS CHAR), 'Polarization',
    CAST(@e2_q6 AS CHAR), 'Frequency of incident light',
    CAST(@e2_q7 AS CHAR), 'Energy',
    CAST(@e2_q8 AS CHAR), 'Mutual Induction',
    CAST(@e2_q9 AS CHAR), 'Kinetic energy, Speed',
    CAST(@e2_q10 AS CHAR), 'Weakly repelled by magnets, Negative magnetic susceptibility'
);
INSERT INTO result (answers, attempt_date, feedback, passed, score, time_taken, user_rank, exam_exam_id, user_id) VALUES
(@ans_e2_sample, DATE_SUB(NOW(6), INTERVAL 20 HOUR), 'Strong grasp on Wave Optics & MI formulas.', 1, 12.0, 990,  1, @e_phy_live, @s_siddharth),
(@ans_e2_sample, DATE_SUB(NOW(6), INTERVAL 14 HOUR), NULL, 1, 11.0, 1110, 2, @e_phy_live, @s_tanvi),
(@ans_e2_sample, DATE_SUB(NOW(6), INTERVAL 10 HOUR), NULL, 1, 9.0,  1350, 3, @e_phy_live, @s_pooja),
(@ans_e2_sample, DATE_SUB(NOW(6), INTERVAL 5 HOUR),  NULL, 1, 8.0,  1500, 4, @e_phy_live, @s_aditya),
(@ans_e2_sample, DATE_SUB(NOW(6), INTERVAL 2 HOUR),  'Focus on soap bubble excess pressure.', 1, 7.0,  1690, 5, @e_phy_live, @s_rutuja);

-- Live Exam 3 (Class 11 CS Live): seeded for 4 students (leave aarav ready to take LIVE!)
SET @ans_e3_sample := JSON_OBJECT(
    CAST(@e3_q1 AS CHAR), '22',
    CAST(@e3_q2 AS CHAR), '15',
    CAST(@e3_q3 AS CHAR), 'XOR gate',
    CAST(@e3_q4 AS CHAR), '&',
    CAST(@e3_q5 AS CHAR), '8192 bits',
    CAST(@e3_q6 AS CHAR), 'do-while loop',
    CAST(@e3_q7 AS CHAR), 'NAND gate, NOR gate',
    CAST(@e3_q8 AS CHAR), 'Encapsulation, Polymorphism'
);
INSERT INTO result (answers, attempt_date, passed, score, time_taken, user_rank, exam_exam_id, user_id) VALUES
(@ans_e3_sample, DATE_SUB(NOW(6), INTERVAL 15 HOUR), 1, 10.0, 720,  1, @e_cs11_live, @s_tanvi),
(@ans_e3_sample, DATE_SUB(NOW(6), INTERVAL 9 HOUR),  1, 9.0,  890,  2, @e_cs11_live, @s_siddharth),
(@ans_e3_sample, DATE_SUB(NOW(6), INTERVAL 4 HOUR),  1, 8.0,  1040, 3, @e_cs11_live, @s_tejas),
(@ans_e3_sample, DATE_SUB(NOW(6), INTERVAL 1 HOUR),  1, 7.0,  1180, 4, @e_cs11_live, @s_gauri);

-- Live Exam 4 (MHT-CET PCM Paid) & Exam 5 (Private Placement): historical recent attempts
SET @ans_e4_sample := JSON_OBJECT(
    CAST(@e4_q1 AS CHAR), '3 cos(3x)',
    CAST(@e4_q2 AS CHAR), '1',
    CAST(@e4_q3 AS CHAR), '0',
    CAST(@e4_q4 AS CHAR), '1/6',
    CAST(@e4_q5 AS CHAR), 'sp3',
    CAST(@e4_q6 AS CHAR), '7',
    CAST(@e4_q7 AS CHAR), 's^-1',
    CAST(@e4_q8 AS CHAR), '2',
    CAST(@e4_q9 AS CHAR), 'Elevation of boiling point, Osmotic pressure',
    CAST(@e4_q10 AS CHAR), 'd/dx(e^x) equals e^x, d/dx(cos x) equals -sin x'
);
INSERT INTO result (answers, attempt_date, passed, score, time_taken, user_rank, exam_exam_id, user_id) VALUES
(@ans_e4_sample, DATE_SUB(NOW(6), INTERVAL 40 HOUR), 1, 11.0, 1280, 1, @e_cet_live, @s_siddharth),
(@ans_e4_sample, DATE_SUB(NOW(6), INTERVAL 30 HOUR), 1, 10.0, 1410, 2, @e_cet_live, @s_pooja),
(@ans_e4_sample, DATE_SUB(NOW(6), INTERVAL 7 HOUR),  1, 9.0,  1560, 3, @e_cet_live, @s_rutuja);

SET @ans_e5_sample := JSON_OBJECT(
    CAST(@e5_q1 AS CHAR), 'GET',
    CAST(@e5_q2 AS CHAR), 'final',
    CAST(@e5_q3 AS CHAR), 'HAVING',
    CAST(@e5_q4 AS CHAR), '443',
    CAST(@e5_q5 AS CHAR), 'Uniquely identifies each row',
    CAST(@e5_q6 AS CHAR), 'Shortest Job First',
    CAST(@e5_q7 AS CHAR), '403 Forbidden, 500 Internal Server Error',
    CAST(@e5_q8 AS CHAR), 'Mutual Exclusion, Circular Wait'
);
INSERT INTO result (answers, attempt_date, passed, score, time_taken, user_rank, exam_exam_id, user_id) VALUES
(@ans_e5_sample, DATE_SUB(NOW(6), INTERVAL 28 HOUR), 1, 10.0, 760, 1, @e_plc_live, @s_ananya),
(@ans_e5_sample, DATE_SUB(NOW(6), INTERVAL 18 HOUR), 1, 9.0,  890, 2, @e_plc_live, @s_rohan),
(@ans_e5_sample, DATE_SUB(NOW(6), INTERVAL 6 HOUR),  1, 8.0,  990, 3, @e_plc_live, @s_sayali);

-- Historical 60–90 day archive attempts on completed DBMS/GATE exams for rich 90d vs 30d vs 7d charts
INSERT INTO result (answers, attempt_date, passed, score, time_taken, user_rank, exam_exam_id, user_id) VALUES
(@ans_e6_7, DATE_SUB(NOW(6), INTERVAL 72 DAY), 1, 8.0, 1210, 10, @e_dbms_done, @s_aditya);

-- -----------------------------------------------------------------------------
-- 8. REVIEWS (8 Approved for Landing Page/Catalog + 2 Pending for Admin Moderation)
-- -----------------------------------------------------------------------------
INSERT INTO reviews (user_id, content, rating, created_at, updated_at, is_approved, is_active) VALUES
(@s_aarav,      'The SPPU Data Structures & Algorithms live unit tests mirror university pattern and Pune IT placement interviews cleanly.', 5, DATE_SUB(NOW(6), INTERVAL 18 DAY), DATE_SUB(NOW(6), INTERVAL 18 DAY), 1, 1),
(@s_ananya,     'Instant grading breakdown after submitting DBMS normalization tests helped our COEP & Pune peer group spot mistakes right away.', 5, DATE_SUB(NOW(6), INTERVAL 15 DAY), DATE_SUB(NOW(6), INTERVAL 15 DAY), 1, 1),
(@s_rohan,      'GATE CS mock series and leaderboard rankings pushed our Nashik Computer Engineering study batch to stay consistent every week.', 5, DATE_SUB(NOW(6), INTERVAL 12 DAY), DATE_SUB(NOW(6), INTERVAL 12 DAY), 1, 1),
(@s_siddharth,  'Class 12 HSC Physics Rotational Dynamics and Wave Optics test bank covers Maharashtra Board numericals thoroughly.', 5, DATE_SUB(NOW(6), INTERVAL 10 DAY), DATE_SUB(NOW(6), INTERVAL 10 DAY), 1, 1),
(@s_tanvi,      'MHT-CET PCM speed drills and chemistry tests gave me exact CET-level timing practice right from Kolhapur.', 4, DATE_SUB(NOW(6), INTERVAL 8 DAY),  DATE_SUB(NOW(6), INTERVAL 8 DAY),  1, 1),
(@s_sayali,     'Clean exam interface without distractions. Multi-select questions work smoothly during live college lab tests.', 5, DATE_SUB(NOW(6), INTERVAL 5 DAY),  DATE_SUB(NOW(6), INTERVAL 5 DAY),  1, 1),
(@s_pooja,      'Class 11 CS number systems and C++ practice quizzes cleared my binary and logic gate fundamentals quickly.', 4, DATE_SUB(NOW(6), INTERVAL 3 DAY),  DATE_SUB(NOW(6), INTERVAL 3 DAY),  1, 1),
(@s_prathamesh, 'Enrollment via Razorpay unlocked the GATE CS test series instantly with email confirmation.', 5, DATE_SUB(NOW(6), INTERVAL 1 DAY),  DATE_SUB(NOW(6), INTERVAL 1 DAY),  1, 1),

-- Pending reviews so AdminReviews moderation queue is testable immediately
(@s_omkar,      'Please add Compiler Design and System Programming modules for SPPU TE Computer students as well.', 4, DATE_SUB(NOW(6), INTERVAL 12 HOUR), DATE_SUB(NOW(6), INTERVAL 12 HOUR), 0, 1),
(@s_rutuja,     'Loved the HSC Board Electrochemistry mock test! Hoping for a Biology MHT-CET series next.', 5, DATE_SUB(NOW(6), INTERVAL 4 HOUR),  DATE_SUB(NOW(6), INTERVAL 4 HOUR),  0, 1);

-- -----------------------------------------------------------------------------
-- 9. CONTACT MESSAGES (6 inquiries for Admin Contact Requests dashboard)
-- -----------------------------------------------------------------------------
INSERT INTO contact_message (name, email, subject, message, status, submitted_at, updated_at, admin_response, reference_number) VALUES
('Prof. Rajeshwar Deshpande', 'r.deshpande.mitpune@gmail.com', 'Department-wide SPPU CE Semester Test Setup',
 'We want to onboard 180 SE and TE Computer Engineering students from our Pune campus for internal objective tests.',
 'REPLIED', DATE_SUB(NOW(6), INTERVAL 14 DAY), DATE_SUB(NOW(6), INTERVAL 13 DAY),
 'Shared instructor bulk-batch onboarding guide and private allow-list workflow.', 'REF-MH-2026-101'),

('Snehalata Sawant', 'snehalata.sawant.junior@gmail.com', 'Class 12 HSC Physics & Chemistry Batch Access',
 'Our junior college in Thane wants private batch invites for 120 HSC Science students.',
 'REPLIED', DATE_SUB(NOW(6), INTERVAL 9 DAY), DATE_SUB(NOW(6), INTERVAL 8 DAY),
 'Enabled Private course invite workflow via CSV email allow-listing.', 'REF-MH-2026-102'),

('Amol Suryawanshi', 'amol.suryawanshi.nashik@gmail.com', 'MHT-CET Speed Test Timer Request',
 'Can instructors configure 90-minute CET mock papers with physics and chemistry combined sections?',
 'IN_PROGRESS', DATE_SUB(NOW(6), INTERVAL 5 DAY), DATE_SUB(NOW(6), INTERVAL 4 DAY),
 NULL, 'REF-MH-2026-103'),

('Priyanka Kulkarni', 'priyanka.kulkarni.it@gmail.com', 'Razorpay Test Receipt Inquiry',
 'One student from Kolhapur completed UPI payment for the GATE CS test series and needs an invoice copy.',
 'IN_PROGRESS', DATE_SUB(NOW(6), INTERVAL 3 DAY), DATE_SUB(NOW(6), INTERVAL 2 DAY),
 NULL, 'REF-MH-2026-104'),

('Nikhil Wagh', 'nikhil.wagh.nagpur@gmail.com', 'Verification OTP Delay on College Wi-Fi',
 'A student from Nagpur Computer Engineering branch did not receive the verification email due to college spam filter.',
 'PENDING', DATE_SUB(NOW(6), INTERVAL 1 DAY), NULL,
 NULL, 'REF-MH-2026-105'),

('Shraddha Bhosale', 'shraddha.bhosale.satara@gmail.com', 'Request for 11th HSC Mathematics Set',
 'Could Prof. Joshi publish Sets, Relations and Trigonometry mock tests for Class 11 HSC students?',
 'PENDING', DATE_SUB(NOW(6), INTERVAL 6 HOUR), NULL,
 NULL, 'REF-MH-2026-106');

SET SQL_SAFE_UPDATES = @prev_safe_updates;

-- =============================================================================
-- PRESENTATION DEMO CHEAT SHEET (All seeded non-admin users use: Password@123)
-- =============================================================================
-- Instructors (Password@123):
--   prof_deshmukh   / makarand.deshmukh@gmail.com  (Engineering CS: DSA, GATE CS Paid ₹499)
--   prof_kulkarni   / snehal.kulkarni@gmail.com    (Engineering CS: DBMS, MITAOE Placement Private Batch)
--   prof_joshi      / vivek.joshi@gmail.com        (11th-12th HSC Physics & MHT-CET Paid ₹349)
--   prof_patwardhan / ashwini.patwardhan@gmail.com (11th HSC CS C++ & Class 12 HSC Chemistry/IT Private)
-- Primary Student Demo Login (Password@123):
--   aarav_shinde    / aarav.shinde@gmail.com
--                    (Enrolled in DSA, DBMS, Phy12, CS11, MHT-CET, MITAOE Batch;
--                     Has Live unattempted exams: E1 DSA, E2 HSC Physics, E3 Class 11 CS;
--                     Has completed Result E6 DBMS to showcase Review/PDF Export;
--                     Has GATE CS Paid ₹499 available in Catalog to demo Razorpay!)
-- =============================================================================
