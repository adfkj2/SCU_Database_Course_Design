-- =============================================================================
--  校园实验室预约与设备管理系统 —— 测试数据装载脚本
--  依赖：01-schema.sql、02-constraints.sql
--  版本：v1.0    作者：李鹏（2024141460031）    日期：2026-12-01
--
--  【可重放性】数据量约 1600 行，生成逻辑用 RAND() 但以固定顺序遍历，
--  且日期一律相对 CURDATE() 计算，因此任何时间点执行都能得到"贴近当下"的
--  数据分布，便于答辩演示与回归测试。
--
--  【受控旁路】历史预约需早于当天，与 BR-02 冲突，故装载期间置 @SEED_MODE=1。
--  该变量只影响"日期窗口"校验，冲突、容量、状态联动等其余规则照常生效。
-- =============================================================================

USE lab_reservation;
SET @SEED_MODE = 1;

-- -----------------------------------------------------------------------------
-- 0. 幂等清空：脚本可重复执行，每次装载得到一套全新且分布一致的数据
-- -----------------------------------------------------------------------------
SET FOREIGN_KEY_CHECKS = 0;
TRUNCATE TABLE reservation_device;
TRUNCATE TABLE approval;
TRUNCATE TABLE violation;
TRUNCATE TABLE reservation;
TRUNCATE TABLE maintenance;
TRUNCATE TABLE device;
TRUNCATE TABLE device_category;
TRUNCATE TABLE announcement;
TRUNCATE TABLE lab;
TRUNCATE TABLE user_role;
TRUNCATE TABLE sys_user;
TRUNCATE TABLE role;
SET FOREIGN_KEY_CHECKS = 1;

-- -----------------------------------------------------------------------------
-- 1. 角色字典
-- -----------------------------------------------------------------------------
INSERT INTO role (role_code, role_name, description) VALUES
('STUDENT',   '学生',       '可查询实验室与设备、提交预约、查看本人预约与违规'),
('TEACHER',   '教师',       '在学生的权限基础上，可预约整间实验室用于教学活动'),
('LAB_ADMIN', '实验室管理员', '负责审批预约、维护实验室与设备台账、处理报修、记录违规'),
('SYS_ADMIN', '系统管理员',  '拥有全部权限，负责用户与角色管理、公告发布');

-- -----------------------------------------------------------------------------
-- 2. 用户（统一口令 Lab@123456，BCrypt cost=10 散列）
-- -----------------------------------------------------------------------------
INSERT INTO sys_user (username, password_hash, real_name, user_no, email, phone, dept) VALUES
('admin',      '$2a$10$DPMxbh9VBZe7vrmH1f3naOkhuD3Xr5KfmpAJLHDJ4OSt3yuIXe5qO', '张明', 'A2024001',    'zhangming@scu.edu.cn',   '13800000001', '实验室与设备管理处'),
('labadmin1',  '$2a$10$DPMxbh9VBZe7vrmH1f3naOkhuD3Xr5KfmpAJLHDJ4OSt3yuIXe5qO', '王磊', 'A2024012',    'wanglei@scu.edu.cn',     '13800000002', '实验室与设备管理处'),
('labadmin2',  '$2a$10$DPMxbh9VBZe7vrmH1f3naOkhuD3Xr5KfmpAJLHDJ4OSt3yuIXe5qO', '陈静', 'A2024018',    'chenjing@scu.edu.cn',    '13800000003', '实验室与设备管理处'),
('t_liuwei',   '$2a$10$DPMxbh9VBZe7vrmH1f3naOkhuD3Xr5KfmpAJLHDJ4OSt3yuIXe5qO', '刘伟', 'T2020011',    'liuwei@scu.edu.cn',      '13800000004', '计算机学院'),
('t_zhaomin',  '$2a$10$DPMxbh9VBZe7vrmH1f3naOkhuD3Xr5KfmpAJLHDJ4OSt3yuIXe5qO', '赵敏', 'T2020025',    'zhaomin@scu.edu.cn',     '13800000005', '计算机学院'),
('t_zhouqiang','$2a$10$DPMxbh9VBZe7vrmH1f3naOkhuD3Xr5KfmpAJLHDJ4OSt3yuIXe5qO', '周强', 'T2020033',    'zhouqiang@scu.edu.cn',   '13800000006', '电子信息学院'),
('s_lipeng',   '$2a$10$DPMxbh9VBZe7vrmH1f3naOkhuD3Xr5KfmpAJLHDJ4OSt3yuIXe5qO', '李鹏', '2024141460031','lipeng@stu.scu.edu.cn',  '13800000007', '计算机学院'),
('s_wangze',   '$2a$10$DPMxbh9VBZe7vrmH1f3naOkhuD3Xr5KfmpAJLHDJ4OSt3yuIXe5qO', '汪泽洋','2024141460019','wangzeyang@stu.scu.edu.cn','13800000008','计算机学院'),
('s_sixiao',   '$2a$10$DPMxbh9VBZe7vrmH1f3naOkhuD3Xr5KfmpAJLHDJ4OSt3yuIXe5qO', '司校江','2024141460117','sixiaojiang@stu.scu.edu.cn','13800000009','计算机学院'),
('s_hanxue',   '$2a$10$DPMxbh9VBZe7vrmH1f3naOkhuD3Xr5KfmpAJLHDJ4OSt3yuIXe5qO', '韩雪', '2024141460042','hanxue@stu.scu.edu.cn',  '13800000010', '计算机学院'),
('s_luoyu',    '$2a$10$DPMxbh9VBZe7vrmH1f3naOkhuD3Xr5KfmpAJLHDJ4OSt3yuIXe5qO', '罗宇', '2024141460058','luoyu@stu.scu.edu.cn',   '13800000011', '计算机学院'),
('s_qiuyi',    '$2a$10$DPMxbh9VBZe7vrmH1f3naOkhuD3Xr5KfmpAJLHDJ4OSt3yuIXe5qO', '邱逸', '2024141460076','qiuyi@stu.scu.edu.cn',   '13800000012', '电子信息学院'),
('s_tanglin',  '$2a$10$DPMxbh9VBZe7vrmH1f3naOkhuD3Xr5KfmpAJLHDJ4OSt3yuIXe5qO', '唐琳', '2024141460090','tanglin@stu.scu.edu.cn', '13800000013', '电子信息学院'),
('s_fangzhi',  '$2a$10$DPMxbh9VBZe7vrmH1f3naOkhuD3Xr5KfmpAJLHDJ4OSt3yuIXe5qO', '方之', '2024141460104','fangzhi@stu.scu.edu.cn', '13800000014', '计算机学院');

-- 角色授予：管理员 1 人、实验室管理员 2 人、教师 3 人、学生 8 人
INSERT INTO user_role (user_id, role_id)
SELECT u.user_id, r.role_id FROM sys_user u JOIN role r ON r.role_code = 'SYS_ADMIN' WHERE u.username = 'admin';
INSERT INTO user_role (user_id, role_id)
SELECT u.user_id, r.role_id FROM sys_user u JOIN role r ON r.role_code = 'LAB_ADMIN'
 WHERE u.username IN ('labadmin1', 'labadmin2');
-- 教师同时具备 TEACHER 与 STUDENT 权限之外的独立身份
INSERT INTO user_role (user_id, role_id)
SELECT u.user_id, r.role_id FROM sys_user u JOIN role r ON r.role_code = 'TEACHER'
 WHERE u.username IN ('t_liuwei', 't_zhaomin', 't_zhouqiang');
INSERT INTO user_role (user_id, role_id)
SELECT u.user_id, r.role_id FROM sys_user u JOIN role r ON r.role_code = 'STUDENT'
 WHERE u.user_no LIKE '2024%';

-- -----------------------------------------------------------------------------
-- 3. 实验室
-- -----------------------------------------------------------------------------
-- 开放窗口一律对齐到时段边界（时段起止：08/10/13/15/17/19/21），
-- 以便 BR-09 的"时段必须完整落在窗口内"可直接用 slot 映射判定。
INSERT INTO lab (lab_code, lab_name, building, room_no, capacity, lab_type, open_start, open_end, status, manager_id, description) VALUES
('LAB-A301', '计算机基础实验室', 'A座', '301', 60, 'TEACHING',   '08:00:00', '21:00:00', 1, (SELECT user_id FROM sys_user WHERE username='labadmin1'), '面向全校公共课的上机实验室，配备 60 台台式工作站'),
('LAB-A302', '程序设计实验室',   'A座', '302', 45, 'TEACHING',   '08:00:00', '21:00:00', 1, (SELECT user_id FROM sys_user WHERE username='labadmin1'), '用于程序设计类课程实验与课程设计'),
('LAB-A401', '网络工程实验室',   'A座', '401', 40, 'TEACHING',   '08:00:00', '19:00:00', 1, (SELECT user_id FROM sys_user WHERE username='labadmin1'), '配备交换机、路由器与网络测试仪，支持组网实验'),
('LAB-B201', '嵌入式系统实验室', 'B座', '201', 30, 'RESEARCH',   '10:00:00', '21:00:00', 1, (SELECT user_id FROM sys_user WHERE username='labadmin2'), '嵌入式开发板、示波器与逻辑分析仪'),
('LAB-B205', '人工智能实验室',   'B座', '205', 24, 'RESEARCH',   '13:00:00', '21:00:00', 1, (SELECT user_id FROM sys_user WHERE username='labadmin2'), 'GPU 服务器与深度学习开发环境，上午用于设备巡检'),
('LAB-C101', '创新创业实验室',   'C座', '101', 80, 'OPEN',       '08:00:00', '21:00:00', 1, (SELECT user_id FROM sys_user WHERE username='labadmin2'), '开放式讨论空间，支持团队项目路演'),
('LAB-C302', '数字媒体实验室',   'C座', '302', 36, 'INNOVATION', '08:00:00', '17:00:00', 1, (SELECT user_id FROM sys_user WHERE username='labadmin1'), '图形工作站与音视频采集设备，仅白天开放'),
('LAB-D103', '电子电路实验室',   'D座', '103', 50, 'TEACHING',   '08:00:00', '21:00:00', 0, (SELECT user_id FROM sys_user WHERE username='labadmin2'), '电路实验与焊接工位，学期检修中暂不开放');

-- -----------------------------------------------------------------------------
-- 4. 设备分类（两级）
-- -----------------------------------------------------------------------------
INSERT INTO device_category (category_id, category_name, parent_id, description) VALUES
(1,  '计算机设备',   NULL, '各类计算终端'),
(2,  '台式工作站',   1,    '固定工位主机与显示器'),
(3,  '便携计算机',   1,    '笔记本与移动工作站'),
(4,  '网络设备',     NULL, '组网与安全设备'),
(5,  '交换机',       4,    '二层/三层交换机'),
(6,  '路由与安全',   4,    '路由器、防火墙'),
(7,  '实验仪器',     NULL, '电子测量与实验仪器'),
(8,  '示波器',       7,    '数字存储示波器'),
(9,  '信号发生器',   7,    '函数/任意波形发生器'),
(10, '多媒体设备',   NULL, '投影、显示与打印'),
(11, '投影与显示',   10,   '投影仪与拼接屏'),
(12, '打印与扫描',   10,   '激光打印机、扫描仪');

-- -----------------------------------------------------------------------------
-- 5. 设备台账（36 台，覆盖 7 个在用实验室）
-- -----------------------------------------------------------------------------
INSERT INTO device (device_code, device_name, category_id, lab_id, model, vendor, purchase_date, price, status, remark) VALUES
('DEV-2023-0001', '图形工作站-01', 2, 1, 'ThinkStation P360', 'Lenovo',  '2023-03-15',  9800.00, 'NORMAL', '公共课上机用'),
('DEV-2023-0002', '图形工作站-02', 2, 1, 'ThinkStation P360', 'Lenovo',  '2023-03-15',  9800.00, 'NORMAL', NULL),
('DEV-2023-0003', '图形工作站-03', 2, 1, 'ThinkStation P360', 'Lenovo',  '2023-03-15',  9800.00, 'NORMAL', NULL),
('DEV-2023-0004', '图形工作站-04', 2, 1, 'ThinkStation P360', 'Lenovo',  '2023-03-15',  9800.00, 'NORMAL', NULL),
('DEV-2023-0005', '图形工作站-05', 2, 1, 'ThinkStation P360', 'Lenovo',  '2023-03-15',  9800.00, 'NORMAL', NULL),
('DEV-2023-0006', '投影仪-A301',   11, 1, 'CB-X06',           'Epson',   '2023-04-02',  4600.00, 'NORMAL', '吊装'),
('DEV-2023-0007', '图形工作站-06', 2, 2, 'OptiPlex 7010',    'Dell',    '2023-05-20',  7600.00, 'NORMAL', NULL),
('DEV-2023-0008', '图形工作站-07', 2, 2, 'OptiPlex 7010',    'Dell',    '2023-05-20',  7600.00, 'NORMAL', NULL),
('DEV-2023-0009', '图形工作站-08', 2, 2, 'OptiPlex 7010',    'Dell',    '2023-05-20',  7600.00, 'NORMAL', NULL),
('DEV-2023-0010', '激光打印机-A302', 12, 2, 'LJ2655DN',       'Lenovo',  '2023-05-20',  1800.00, 'NORMAL', NULL),
('DEV-2023-0011', '三层交换机-01', 5, 3, 'S5720-28X',        'Huawei',  '2023-06-10',  8200.00, 'NORMAL', '网络实验核心设备'),
('DEV-2023-0012', '三层交换机-02', 5, 3, 'S5720-28X',        'Huawei',  '2023-06-10',  8200.00, 'NORMAL', NULL),
('DEV-2023-0013', '二层交换机-01', 5, 3, 'S1720-28GWR',      'Huawei',  '2023-06-10',  2400.00, 'NORMAL', NULL),
('DEV-2023-0014', '二层交换机-02', 5, 3, 'S1720-28GWR',      'Huawei',  '2023-06-10',  2400.00, 'NORMAL', NULL),
('DEV-2023-0015', '企业路由器-01', 6, 3, 'AR2220',           'Huawei',  '2023-06-10',  6800.00, 'NORMAL', NULL),
('DEV-2023-0016', '防火墙-01',     6, 3, 'USG6000V',         'Huawei',  '2023-06-10', 12500.00, 'NORMAL', '虚拟化部署'),
('DEV-2023-0017', '嵌入式开发板-01', 2, 4, 'STM32F407',      'ST',      '2023-09-01',  680.00, 'NORMAL', '教学套件'),
('DEV-2023-0018', '嵌入式开发板-02', 2, 4, 'STM32F407',      'ST',      '2023-09-01',  680.00, 'NORMAL', NULL),
('DEV-2023-0019', '嵌入式开发板-03', 2, 4, 'STM32F407',      'ST',      '2023-09-01',  680.00, 'NORMAL', NULL),
('DEV-2023-0020', '数字示波器-01', 8, 4, 'DS1102Z-E',        'RIGOL',   '2023-09-01',  3200.00, 'NORMAL', '100MHz 双通道'),
('DEV-2023-0021', '数字示波器-02', 8, 4, 'DS1102Z-E',        'RIGOL',   '2023-09-01',  3200.00, 'NORMAL', NULL),
('DEV-2023-0022', '信号发生器-01', 9, 4, 'DG1022Z',          'RIGOL',   '2023-09-01',  2800.00, 'NORMAL', NULL),
('DEV-2023-0023', 'GPU服务器-01', 2, 5, 'PowerEdge R750',   'Dell',    '2023-11-10', 86000.00, 'NORMAL', '双卡 A100'),
('DEV-2023-0024', 'GPU服务器-02', 2, 5, 'PowerEdge R750',   'Dell',    '2023-11-10', 86000.00, 'NORMAL', NULL),
('DEV-2023-0025', '移动工作站-01', 3, 5, 'ThinkPad P16',     'Lenovo',  '2024-01-08', 16800.00, 'NORMAL', '外借需审批'),
('DEV-2023-0026', '移动工作站-02', 3, 5, 'ThinkPad P16',     'Lenovo',  '2024-01-08', 16800.00, 'NORMAL', NULL),
('DEV-2023-0027', '移动工作站-03', 3, 5, 'ThinkPad P16',     'Lenovo',  '2024-01-08', 16800.00, 'NORMAL', NULL),
('DEV-2023-0028', '激光投影仪-C101', 11, 6, 'CB-L200F',      'Epson',   '2024-02-18',  9800.00, 'NORMAL', '路演用'),
('DEV-2023-0029', '无线投屏器-01', 11, 6, 'Miracast Pro',    'BenQ',    '2024-02-18',  1200.00, 'NORMAL', NULL),
('DEV-2023-0030', '图形工作站-09', 2, 7, 'Precision 3660',   'Dell',    '2024-03-06', 12800.00, 'NORMAL', '音视频剪辑'),
('DEV-2023-0031', '图形工作站-10', 2, 7, 'Precision 3660',   'Dell',    '2024-03-06', 12800.00, 'NORMAL', NULL),
('DEV-2023-0032', '扫描仪-C302',   12, 7, 'DS-770',          'Epson',   '2024-03-06',  3600.00, 'NORMAL', NULL),
('DEV-2023-0033', '数字示波器-03', 8, 8, 'DS1102Z-E',        'RIGOL',   '2022-09-01',  3200.00, 'SCRAPPED', '屏幕损坏已报废'),
('DEV-2023-0034', '信号发生器-02', 9, 8, 'DG1022Z',          'RIGOL',   '2022-09-01',  2800.00, 'NORMAL', NULL),
('DEV-2023-0035', '台式工作站-09', 2, 8, 'OptiPlex 7010',    'Dell',    '2022-09-01',  7600.00, 'NORMAL', NULL),
('DEV-2023-0036', '投影仪-D103',   11, 8, 'CB-X06',           'Epson',   '2022-09-01',  4600.00, 'NORMAL', NULL);

-- -----------------------------------------------------------------------------
-- 6. 公告
-- -----------------------------------------------------------------------------
INSERT INTO announcement (title, content, publisher_id, category, is_top, publish_time, status) VALUES
('关于实验室预约系统上线试运行的通知',
 '校园实验室预约与设备管理系统即日起上线试运行。学生与教师可通过统一身份认证登录后预约实验室及借用设备，试运行期间如遇问题请联系实验室与设备管理处。',
 (SELECT user_id FROM sys_user WHERE username='admin'), 'GENERAL', 1, DATE_SUB(NOW(), INTERVAL 20 DAY), 1),
('D座103电子电路实验室学期检修公告',
 'D座103电子电路实验室自本周起进行学期设备检修，检修期间暂停对外开放预约，预计两周后恢复，请有使用需求的师生改约其他实验室。',
 (SELECT user_id FROM sys_user WHERE username='labadmin2'), 'MAINTENANCE', 1, DATE_SUB(NOW(), INTERVAL 9 DAY), 1),
('实验室预约与违约管理办法（试行）',
 '为提升实验室资源利用率，同一用户单次预约不得超过 2 个连续时段；预约通过后未按时使用累计 3 次者，暂停预约权限一个月。',
 (SELECT user_id FROM sys_user WHERE username='admin'), 'POLICY', 0, DATE_SUB(NOW(), INTERVAL 30 DAY), 1),
('关于设备借用归还时限的提醒',
 '借用移动工作站等便携设备须在预约时段结束前归还，逾期未还将记违规一次并扣 1 分。',
 (SELECT user_id FROM sys_user WHERE username='labadmin1'), 'GENERAL', 0, DATE_SUB(NOW(), INTERVAL 5 DAY), 1),
('A座302程序设计实验室周末开放时间调整',
 '因课程安排调整，A座302实验室周末开放时间调整为 09:00-18:00，工作日不变。',
 (SELECT user_id FROM sys_user WHERE username='labadmin1'), 'GENERAL', 0, DATE_SUB(NOW(), INTERVAL 2 DAY), 1);

-- =============================================================================
--  7. 业务流水生成（预约 / 审批 / 维修 / 违规）
-- =============================================================================

DROP PROCEDURE IF EXISTS sp_seed_reservations;
DELIMITER $$
CREATE PROCEDURE sp_seed_reservations()
BEGIN
    DECLARE v_day INT DEFAULT -60;          -- 从 60 天前开始生成
    DECLARE v_lab_idx INT;
    DECLARE v_slot INT;
    DECLARE v_len INT;
    DECLARE v_lab_id INT;
    DECLARE v_mgr BIGINT;
    DECLARE v_user BIGINT;
    DECLARE v_date DATE;
    DECLARE v_wd INT;
    DECLARE v_p DECIMAL(5,3);
    DECLARE v_cnt INT;
    DECLARE v_res BIGINT;
    DECLARE v_rand DECIMAL(6,4);
    DECLARE v_off INT;
    DECLARE v_lab_status TINYINT;
    DECLARE v_created DATETIME;
    DECLARE v_open_s TIME;
    DECLARE v_open_e TIME;
    DECLARE v_book_s TIME;
    DECLARE v_book_e TIME;

    WHILE v_day <= 14 DO
        SET v_date = DATE_ADD(CURDATE(), INTERVAL v_day DAY);
        SET v_wd = WEEKDAY(v_date) + 1;     -- 周一=1 … 周日=7
        SET v_lab_idx = 1;
        WHILE v_lab_idx <= 8 DO
            -- MySQL 的 LIMIT 不接受算术表达式，偏移量需先落到变量
            SET v_off = v_lab_idx - 1;
            SELECT lab_id, manager_id, status, open_start, open_end
              INTO v_lab_id, v_mgr, v_lab_status, v_open_s, v_open_e
              FROM lab ORDER BY lab_id LIMIT v_off, 1;

            SET v_slot = 1;
            WHILE v_slot <= 6 DO
                -- 时段热度曲线：下午 2-4 段最高，晚间最低；周二至周四整体更热
                SET v_p = CASE v_slot
                            WHEN 1 THEN 0.160 WHEN 2 THEN 0.330 WHEN 3 THEN 0.400
                            WHEN 4 THEN 0.310 WHEN 5 THEN 0.200 ELSE 0.110 END;
                IF v_wd BETWEEN 2 AND 4 THEN
                    SET v_p = v_p + 0.130;
                ELSEIF v_wd IN (6, 7) THEN
                    SET v_p = v_p - 0.090;
                END IF;

                -- 停用实验室（LAB-D103）不产生预约，符合 BR-04
                IF v_lab_status = 1 AND RAND() < v_p THEN
                    SET v_len = IF(RAND() < 0.28, 2, 1);
                    IF v_slot + v_len - 1 > 6 THEN
                        SET v_len = 1;
                    END IF;

                    -- BR-09：时段必须完整落在实验室开放窗口内
                    SET v_book_s = ELT(v_slot, '08:00:00', '10:00:00', '13:00:00', '15:00:00', '17:00:00', '19:00:00');
                    SET v_book_e = ELT(v_slot + v_len - 1, '10:00:00', '12:00:00', '15:00:00', '17:00:00', '19:00:00', '21:00:00');
                    IF v_book_s < v_open_s OR v_book_e > v_open_e THEN
                        SET v_cnt = -1;   -- 窗口外，跳过本轮生成
                    ELSE
                    -- 时段占用预检（与触发器 BR-05 同口径，避免整单回滚）
                    SELECT COUNT(*) INTO v_cnt
                      FROM reservation r
                     WHERE r.lab_id = v_lab_id
                       AND r.reserve_date = v_date
                       AND r.status IN ('PENDING', 'APPROVED')
                       AND r.start_slot <= v_slot + v_len - 1
                       AND r.end_slot >= v_slot;

                    IF v_cnt = 0 THEN
                        SET v_user = (SELECT user_id FROM sys_user
                                       WHERE username NOT IN ('admin', 'labadmin1', 'labadmin2')
                                       ORDER BY RAND() LIMIT 1);

                        -- 提交时间必须落在过去：未来预约的提交时间取"最近 72 小时内"，
                        -- 历史预约取"使用日前 1~4 天"。否则会出现负的待办天数。
                        SET v_created = IF(v_day >= 0,
                                           DATE_SUB(NOW(), INTERVAL FLOOR(RAND() * 72) HOUR),
                                           DATE_SUB(v_date, INTERVAL 1 + FLOOR(RAND() * 4) DAY));

                        INSERT INTO reservation
                            (user_id, lab_id, reserve_date, start_slot, end_slot,
                             purpose, attendee_count, status, created_at, updated_at)
                        VALUES
                            (v_user, v_lab_id, v_date, v_slot, v_slot + v_len - 1,
                             ELT(1 + FLOOR(RAND() * 5),
                                 '课程实验上机', '课程设计调试', '科研项目实验',
                                 '学科竞赛备赛', '小组讨论与答辩演练'),
                             1 + FLOOR(RAND() * GREATEST(1, (SELECT capacity FROM lab WHERE lab_id = v_lab_id) / 3)),
                             'PENDING',
                             v_created,
                             v_created);
                        SET v_res = LAST_INSERT_ID();

                        -- 结果分布：历史多为已终结，未来多为待审批/已通过
                        SET v_rand = RAND();
                        IF v_date < CURDATE() THEN
                            IF v_rand < 0.76 THEN
                                -- 已通过；其中约一成未核销（后续可记为 NO_SHOW 违规）
                                INSERT INTO approval (reservation_id, approver_id, decision, comment, approved_at)
                                VALUES (v_res, v_mgr, 'APPROVED', '符合使用条件，准予使用',
                                        DATE_SUB(v_date, INTERVAL 1 DAY));
                                IF RAND() < 0.88 THEN
                                    UPDATE reservation SET status = 'FINISHED' WHERE reservation_id = v_res;
                                END IF;
                            ELSEIF v_rand < 0.88 THEN
                                INSERT INTO approval (reservation_id, approver_id, decision, comment, approved_at)
                                VALUES (v_res, v_mgr, 'REJECTED', '该时段已有教学任务占用，请改约',
                                        DATE_SUB(v_date, INTERVAL 1 DAY));
                            ELSEIF v_rand < 0.95 THEN
                                UPDATE reservation SET status = 'CANCELLED' WHERE reservation_id = v_res;
                            END IF;
                            -- 其余保留 PENDING：用于验证"超时未处理"的待办口径
                        ELSE
                            IF v_rand < 0.45 THEN
                                INSERT INTO approval (reservation_id, approver_id, decision, comment, approved_at)
                                VALUES (v_res, v_mgr, 'APPROVED', '符合使用条件，准予使用', NOW());
                            ELSEIF v_rand < 0.55 THEN
                                INSERT INTO approval (reservation_id, approver_id, decision, comment, approved_at)
                                VALUES (v_res, v_mgr, 'REJECTED', '使用事由不明确，请补充说明后重新提交', NOW());
                            ELSEIF v_rand < 0.70 THEN
                                UPDATE reservation SET status = 'CANCELLED' WHERE reservation_id = v_res;
                            END IF;
                        END IF;
                    END IF;
                    SET v_slot = v_slot + v_len;
                    END IF;   -- 结束 BR-09 窗口判断
                ELSE
                    SET v_slot = v_slot + 1;
                END IF;
            END WHILE;
            SET v_lab_idx = v_lab_idx + 1;
        END WHILE;
        SET v_day = v_day + 1;
    END WHILE;
END$$
DELIMITER ;

CALL sp_seed_reservations();
DROP PROCEDURE sp_seed_reservations;

-- -----------------------------------------------------------------------------
-- 7.2 报修维护流水（近 6 个月，支撑故障排行与月度趋势）
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_seed_maintenance;
DELIMITER $$
CREATE PROCEDURE sp_seed_maintenance()
BEGIN
    DECLARE i INT DEFAULT 1;
    DECLARE v_dev BIGINT;
    DECLARE v_reporter BIGINT;
    DECLARE v_handler BIGINT;
    DECLARE v_time DATETIME;
    DECLARE v_status VARCHAR(16);
    DECLARE v_finish DATETIME;
    DECLARE v_cost DECIMAL(10,2);
    DECLARE v_type VARCHAR(20);
    DECLARE v_fault VARCHAR(300);
    DECLARE v_mid BIGINT;

    WHILE i <= 96 DO
        -- 加权随机抽取设备：示波器与台式工作站故障率偏高，符合真实运维分布。
        -- 采用指数竞赛法 -LN(RAND())/weight 实现按权重抽样；
        -- 若写成 ORDER BY weight + RAND()，权重最小者会恒被选中，样本将全部偏斜到单一类别。
        -- 已报废设备不再产生新的报修单。
        SELECT d.device_id INTO v_dev
          FROM device d
         WHERE d.status <> 'SCRAPPED'
         ORDER BY -LOG(RAND()) / (CASE d.category_id
                                    WHEN 8 THEN 3.0    -- 示波器
                                    WHEN 2 THEN 2.0    -- 台式工作站
                                    WHEN 5 THEN 1.5    -- 交换机
                                    ELSE 1.0 END)
         LIMIT 1;

        -- 报修时间：近 180 天内随机
        SET v_time = DATE_SUB(NOW(), INTERVAL FLOOR(RAND() * 180) DAY);
        SET v_time = DATE_ADD(v_time, INTERVAL FLOOR(RAND() * 10) HOUR);

        SET v_type = ELT(1 + FLOOR(RAND() * 4), 'HARDWARE', 'SOFTWARE', 'NETWORK', 'OTHER');
        SET v_fault = CASE v_type
            WHEN 'HARDWARE' THEN ELT(1 + FLOOR(RAND() * 4), '主机无法加电，疑似电源故障', '显示器花屏并伴随闪屏', '键盘部分按键失灵', '设备运行噪音异常增大')
            WHEN 'SOFTWARE' THEN ELT(1 + FLOOR(RAND() * 3), '系统启动进入蓝屏循环', '预装开发环境无法启动', '驱动与当前系统版本不兼容')
            WHEN 'NETWORK' THEN ELT(1 + FLOOR(RAND() * 3), '网口指示灯不亮，无法联网', '交换机端口频繁丢包', '无线投屏连接不稳定')
            ELSE ELT(1 + FLOOR(RAND() * 3), '设备外壳破损', '风扇积尘导致过热保护', '线缆接口松动')
        END;

        SET v_reporter = (SELECT user_id FROM sys_user WHERE username NOT IN ('admin') ORDER BY RAND() LIMIT 1);
        SET v_handler  = (SELECT user_id FROM sys_user WHERE username IN ('labadmin1', 'labadmin2') ORDER BY RAND() LIMIT 1);

        -- 状态分布：越早的单越可能已结单
        IF DATEDIFF(NOW(), v_time) > 14 THEN
            SET v_status = IF(RAND() < 0.92, 'CLOSED', 'DONE');
        ELSEIF DATEDIFF(NOW(), v_time) > 5 THEN
            SET v_status = ELT(1 + FLOOR(RAND() * 3), 'PROCESSING', 'DONE', 'CLOSED');
        ELSE
            SET v_status = ELT(1 + FLOOR(RAND() * 3), 'REPORTED', 'REPORTED', 'PROCESSING');
        END IF;

        IF v_status IN ('DONE', 'CLOSED') THEN
            SET v_finish = DATE_ADD(v_time, INTERVAL (1 + FLOOR(RAND() * 6)) DAY);
            SET v_cost = ROUND(RAND() * 800, 2);
        ELSE
            SET v_finish = NULL;
        END IF;

        INSERT INTO maintenance
            (device_id, reporter_id, fault_type, fault_desc, report_time, handler_id, status, finish_time, cost)
        VALUES
            (v_dev, v_reporter, v_type, v_fault, v_time, v_handler, v_status, v_finish, COALESCE(v_cost, 0));

        SET i = i + 1;
    END WHILE;
END$$
DELIMITER ;

CALL sp_seed_maintenance();
DROP PROCEDURE sp_seed_maintenance;

-- 触发器只保证"入库那一刻"的联动，批量装载后统一以报修单为准做一次状态归位
UPDATE device d
   SET d.status = CASE
        WHEN EXISTS (SELECT 1 FROM maintenance m
                      WHERE m.device_id = d.device_id AND m.status IN ('REPORTED', 'PROCESSING'))
             THEN 'MAINTENANCE' ELSE 'NORMAL' END
 WHERE d.status <> 'SCRAPPED';

-- -----------------------------------------------------------------------------
-- 7.3 预约设备关联（每个已通过的未来预约最多附带 2 台同实验室设备）
-- -----------------------------------------------------------------------------
INSERT INTO reservation_device (reservation_id, device_id, quantity)
SELECT reservation_id, device_id, 1
  FROM (SELECT r.reservation_id,
               d.device_id,
               ROW_NUMBER() OVER (PARTITION BY r.reservation_id ORDER BY d.device_id) AS rn
          FROM reservation r
          JOIN device d ON d.lab_id = r.lab_id AND d.status = 'NORMAL'
         WHERE r.status = 'APPROVED' AND r.reserve_date >= CURDATE()) t
 WHERE t.rn <= 2;

-- -----------------------------------------------------------------------------
-- 7.4 违规记录（覆盖全部类型；单用户累计不超过 2 分以免影响演示）
-- -----------------------------------------------------------------------------
INSERT INTO violation (user_id, reservation_id, type, description, points, recorded_by, recorded_at)
SELECT r.user_id, r.reservation_id, 'NO_SHOW', '预约通过后未按时到场使用', 1,
       (SELECT manager_id FROM lab WHERE lab_id = r.lab_id),
       DATE_ADD(r.reserve_date, INTERVAL 1 DAY)
  FROM reservation r
 WHERE r.status IN ('APPROVED', 'FINISHED') AND r.reserve_date < CURDATE()
 ORDER BY r.reserve_date DESC LIMIT 4;

INSERT INTO violation (user_id, reservation_id, type, description, points, recorded_by, recorded_at)
SELECT r.user_id, r.reservation_id, 'LATE_CANCEL', '临近使用时段不足 2 小时取消，占用他人预约机会', 1,
       (SELECT manager_id FROM lab WHERE lab_id = r.lab_id),
       DATE_ADD(r.reserve_date, INTERVAL 1 DAY)
  FROM reservation r
 WHERE r.status = 'CANCELLED' AND r.reserve_date < CURDATE()
 ORDER BY r.reserve_date DESC LIMIT 2;

-- 注意：violation 的 AFTER INSERT 触发器会更新 sys_user，若同一语句又读取 sys_user
-- 将触发 MySQL 错误 1442（trigger 不得更新被外层语句使用中的表）。
-- 因此先用变量解析出用户 ID，再以纯字面量插入。
SET @u_luoyu   = (SELECT user_id FROM sys_user WHERE username = 's_luoyu');
SET @u_tanglin = (SELECT user_id FROM sys_user WHERE username = 's_tanglin');
SET @u_la1     = (SELECT user_id FROM sys_user WHERE username = 'labadmin1');
SET @u_la2     = (SELECT user_id FROM sys_user WHERE username = 'labadmin2');

INSERT INTO violation (user_id, reservation_id, type, description, points, recorded_by, recorded_at) VALUES
(@u_luoyu,   NULL, 'OVERDUE_RETURN', '借用移动工作站逾期 2 天归还', 1, @u_la1, DATE_SUB(NOW(), INTERVAL 18 DAY)),
(@u_tanglin, NULL, 'DAMAGE',         '实验过程中损坏示波器探头，需照价赔偿', 1, @u_la2, DATE_SUB(NOW(), INTERVAL 6 DAY));

-- -----------------------------------------------------------------------------
-- 8. 数据量自检
-- -----------------------------------------------------------------------------
SET @SEED_MODE = NULL;

SELECT 'role' AS t, COUNT(*) AS n FROM role
UNION ALL SELECT 'sys_user', COUNT(*) FROM sys_user
UNION ALL SELECT 'user_role', COUNT(*) FROM user_role
UNION ALL SELECT 'lab', COUNT(*) FROM lab
UNION ALL SELECT 'device_category', COUNT(*) FROM device_category
UNION ALL SELECT 'device', COUNT(*) FROM device
UNION ALL SELECT 'reservation', COUNT(*) FROM reservation
UNION ALL SELECT 'reservation_device', COUNT(*) FROM reservation_device
UNION ALL SELECT 'approval', COUNT(*) FROM approval
UNION ALL SELECT 'maintenance', COUNT(*) FROM maintenance
UNION ALL SELECT 'violation', COUNT(*) FROM violation
UNION ALL SELECT 'announcement', COUNT(*) FROM announcement;
