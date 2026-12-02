-- =============================================================================
--  校园实验室预约与设备管理系统 —— 数据库结构定义（DDL）
--  DBMS  : MySQL 8.0.16+（CHECK 约束自 8.0.16 起生效）
--  版本  : v1.0
--  作者  : 李鹏（2024141460031）
--  日期  : 2026-12-01
--
--  【SDD 约定】本文件是数据模型的唯一事实源（Single Source of Truth）。
--  设计文档第三章的"表结构"章节、接口契约中的字段，均以本文件为准；
--  若文档与脚本冲突，以脚本为准并回写文档。
--
--  命名约定：snake_case；主键统一 <表名去复数>_id；时间戳统一 created_at/updated_at。
--  字符集  ：utf8mb4（支持中文与 emoji，避免排序/存储截断问题）。
-- =============================================================================

DROP DATABASE IF EXISTS lab_reservation;
CREATE DATABASE lab_reservation
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_general_ci;
USE lab_reservation;

-- 关闭外键检查以便按任意顺序重复执行（建表完成后重新开启）
SET FOREIGN_KEY_CHECKS = 0;

-- -----------------------------------------------------------------------------
-- 1. role  角色字典表
--    设计说明：角色为封闭枚举（4 种），独立成表而非在用户表内置枚举字段，
--    使得"用户-角色"多对多联系可以落到联系表，且新增角色无需改表结构。
-- -----------------------------------------------------------------------------
DROP TABLE IF EXISTS role;
CREATE TABLE role (
    role_id     TINYINT      NOT NULL AUTO_INCREMENT COMMENT '角色ID',
    role_code   VARCHAR(20)  NOT NULL                COMMENT '角色编码：STUDENT/TEACHER/LAB_ADMIN/SYS_ADMIN',
    role_name   VARCHAR(32)  NOT NULL                COMMENT '角色名称',
    description VARCHAR(200) NULL     DEFAULT NULL   COMMENT '角色说明',
    PRIMARY KEY (role_id),
    UNIQUE KEY uk_role_code (role_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '角色字典表';

-- -----------------------------------------------------------------------------
-- 2. sys_user  用户表（学生 / 教师 / 管理员统一存储，靠 user_role 区分身份）
--    violation_count 为冗余统计字段，由触发器维护，用于快速判定"是否停用预约权限"，
--    避免每次下预约单都聚合 violation 表（空间换时间）。
-- -----------------------------------------------------------------------------
DROP TABLE IF EXISTS sys_user;
CREATE TABLE sys_user (
    user_id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    username        VARCHAR(32)  NOT NULL                COMMENT '登录名',
    password_hash   CHAR(60)     NOT NULL                COMMENT 'BCrypt 口令散列（固定 60 字符）',
    real_name       VARCHAR(32)  NOT NULL                COMMENT '真实姓名',
    user_no         VARCHAR(20)  NOT NULL                COMMENT '学号/工号',
    email           VARCHAR(64)  NOT NULL                COMMENT '电子邮箱',
    phone           VARCHAR(11)  NULL     DEFAULT NULL   COMMENT '手机号（11位）',
    dept            VARCHAR(64)  NULL     DEFAULT NULL   COMMENT '所属学院/部门',
    status          TINYINT      NOT NULL DEFAULT 1      COMMENT '账号状态：1正常 0停用',
    violation_count SMALLINT     NOT NULL DEFAULT 0      COMMENT '累计违约分值（冗余，触发器维护）',
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (user_id),
    UNIQUE KEY uk_user_username (username),
    UNIQUE KEY uk_user_no (user_no),
    UNIQUE KEY uk_user_email (email),
    CONSTRAINT ck_user_status    CHECK (status IN (0, 1)),
    CONSTRAINT ck_user_violation CHECK (violation_count >= 0),
    CONSTRAINT ck_user_phone_len CHECK (phone IS NULL OR CHAR_LENGTH(phone) = 11)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户表';

-- -----------------------------------------------------------------------------
-- 3. user_role  用户角色联系表（M:N）
--    复合主键天然防止同一用户被重复授予同一角色。
-- -----------------------------------------------------------------------------
DROP TABLE IF EXISTS user_role;
CREATE TABLE user_role (
    user_id    BIGINT   NOT NULL COMMENT '用户ID',
    role_id    TINYINT  NOT NULL COMMENT '角色ID',
    granted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '授予时间',
    PRIMARY KEY (user_id, role_id),
    KEY idx_ur_role (role_id),
    CONSTRAINT fk_ur_user FOREIGN KEY (user_id) REFERENCES sys_user (user_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_ur_role FOREIGN KEY (role_id) REFERENCES role (role_id)     ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户角色联系表';

-- -----------------------------------------------------------------------------
-- 4. lab  实验室表
--    (building, room_no) 唯一：同一楼栋的房间号不可能重复，等价于"物理位置唯一"。
--    open_start/open_end 为可预约窗口，细粒度时段划分见 reservation.start_slot。
-- -----------------------------------------------------------------------------
DROP TABLE IF EXISTS lab;
CREATE TABLE lab (
    lab_id      INT          NOT NULL AUTO_INCREMENT COMMENT '实验室ID',
    lab_code    VARCHAR(20)  NOT NULL                COMMENT '实验室编号（如 LAB-A301）',
    lab_name    VARCHAR(64)  NOT NULL                COMMENT '实验室名称',
    building    VARCHAR(32)  NOT NULL                COMMENT '所在楼栋',
    room_no     VARCHAR(16)  NOT NULL                COMMENT '房间号',
    capacity    SMALLINT     NOT NULL                COMMENT '额定容纳人数',
    lab_type    VARCHAR(20)  NOT NULL DEFAULT 'TEACHING' COMMENT '类型：TEACHING/RESEARCH/INNOVATION/OPEN',
    open_start  TIME         NOT NULL DEFAULT '08:00:00' COMMENT '每日开放起始',
    open_end    TIME         NOT NULL DEFAULT '21:00:00' COMMENT '每日开放结束',
    status      TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1开放 0停用',
    manager_id  BIGINT       NULL     DEFAULT NULL   COMMENT '负责管理员（sys_user.user_id）',
    description VARCHAR(500) NULL     DEFAULT NULL   COMMENT '简介与设备概况',
    PRIMARY KEY (lab_id),
    UNIQUE KEY uk_lab_code (lab_code),
    UNIQUE KEY uk_lab_location (building, room_no),
    KEY idx_lab_manager (manager_id),
    CONSTRAINT ck_lab_capacity CHECK (capacity > 0 AND capacity <= 500),
    CONSTRAINT ck_lab_status   CHECK (status IN (0, 1)),
    CONSTRAINT ck_lab_type     CHECK (lab_type IN ('TEACHING', 'RESEARCH', 'INNOVATION', 'OPEN')),
    CONSTRAINT ck_lab_open     CHECK (open_start < open_end),
    CONSTRAINT fk_lab_manager  FOREIGN KEY (manager_id) REFERENCES sys_user (user_id) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '实验室表';

-- -----------------------------------------------------------------------------
-- 5. device_category  设备分类表（自关联树，支持二级分类）
-- -----------------------------------------------------------------------------
DROP TABLE IF EXISTS device_category;
CREATE TABLE device_category (
    category_id   INT         NOT NULL AUTO_INCREMENT COMMENT '分类ID',
    category_name VARCHAR(32) NOT NULL                COMMENT '分类名称',
    parent_id     INT         NULL     DEFAULT NULL   COMMENT '上级分类ID（NULL 为一级分类）',
    description   VARCHAR(200) NULL    DEFAULT NULL   COMMENT '分类说明',
    PRIMARY KEY (category_id),
    UNIQUE KEY uk_category_name (category_name),
    KEY idx_category_parent (parent_id),
    CONSTRAINT fk_category_parent FOREIGN KEY (parent_id) REFERENCES device_category (category_id)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '设备分类表';

-- -----------------------------------------------------------------------------
-- 6. device  设备台账表
--    status 与 maintenance 表联动（触发器 trg_maintenance_au 维护）：
--    报修即转 MAINTENANCE，维修完结转回 NORMAL，报废（SCRAPPED）不可逆。
-- -----------------------------------------------------------------------------
DROP TABLE IF EXISTS device;
CREATE TABLE device (
    device_id     BIGINT       NOT NULL AUTO_INCREMENT COMMENT '设备ID',
    device_code   VARCHAR(32)  NOT NULL                COMMENT '资产编号',
    device_name   VARCHAR(64)  NOT NULL                COMMENT '设备名称',
    category_id   INT          NOT NULL                COMMENT '所属分类',
    lab_id        INT          NOT NULL                COMMENT '所属实验室',
    model         VARCHAR(64)  NULL     DEFAULT NULL   COMMENT '型号',
    vendor        VARCHAR(64)  NULL     DEFAULT NULL   COMMENT '厂商',
    purchase_date DATE         NULL     DEFAULT NULL   COMMENT '购置日期',
    price         DECIMAL(10, 2) NULL   DEFAULT 0.00   COMMENT '购置单价（元）',
    status        VARCHAR(16)  NOT NULL DEFAULT 'NORMAL' COMMENT '状态：NORMAL/MAINTENANCE/SCRAPPED',
    remark        VARCHAR(200) NULL     DEFAULT NULL   COMMENT '备注',
    PRIMARY KEY (device_id),
    UNIQUE KEY uk_device_code (device_code),
    KEY idx_device_category (category_id),
    KEY idx_device_lab (lab_id),
    KEY idx_device_status (status),
    CONSTRAINT ck_device_status CHECK (status IN ('NORMAL', 'MAINTENANCE', 'SCRAPPED')),
    CONSTRAINT ck_device_price  CHECK (price IS NULL OR price >= 0),
    CONSTRAINT fk_device_category FOREIGN KEY (category_id) REFERENCES device_category (category_id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_device_lab FOREIGN KEY (lab_id) REFERENCES lab (lab_id)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '设备台账表';

-- -----------------------------------------------------------------------------
-- 7. reservation  预约表（核心业务表）
--
--    时段模型：一天划分为 6 个固定时段（slot），预约以"起始时段-结束时段"
--    的闭区间 [start_slot, end_slot] 表示（含首含尾），因此：
--        时长（小时）= (end_slot - start_slot + 1) × 2
--        冲突判定    = r.start_slot <= NEW.end_slot AND r.end_slot >= NEW.start_slot
--    选择闭区间而非半开区间的原因：UI 上用户选择"13:00 至 15:00"即第 3 时段到
--    第 3 时段，无需引入 7 号边界值，避免"第 6 时段无法预约"的经典边界错误。
--
--    时段定义（同时作为前端常量与热力图纵轴）：
--      1 = 08:00-10:00   2 = 10:00-12:00   3 = 13:00-15:00
--      4 = 15:00-17:00   5 = 17:00-19:00   6 = 19:00-21:00
--
--    状态机：PENDING → APPROVED → FINISHED
--                     ↘ REJECTED
--            PENDING/APPROVED → CANCELLED（用户主动取消）
-- -----------------------------------------------------------------------------
DROP TABLE IF EXISTS reservation;
CREATE TABLE reservation (
    reservation_id BIGINT       NOT NULL AUTO_INCREMENT COMMENT '预约ID',
    user_id        BIGINT       NOT NULL                COMMENT '预约人',
    lab_id         INT          NOT NULL                COMMENT '预约实验室',
    reserve_date   DATE         NOT NULL                COMMENT '使用日期',
    start_slot     TINYINT      NOT NULL                COMMENT '起始时段 1-6',
    end_slot       TINYINT      NOT NULL                COMMENT '结束时段 1-6（含该时段）',
    purpose        VARCHAR(200) NOT NULL                COMMENT '使用事由',
    attendee_count SMALLINT     NOT NULL DEFAULT 1      COMMENT '使用人数',
    status         VARCHAR(16)  NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING/APPROVED/REJECTED/CANCELLED/FINISHED',
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
    updated_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (reservation_id),
    KEY idx_res_lab_date (lab_id, reserve_date, status),
    KEY idx_res_user_date (user_id, reserve_date),
    KEY idx_res_status (status),
    CONSTRAINT ck_res_slot   CHECK (start_slot BETWEEN 1 AND 6 AND end_slot BETWEEN 1 AND 6
                                     AND start_slot <= end_slot),
    CONSTRAINT ck_res_people CHECK (attendee_count > 0),
    CONSTRAINT ck_res_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED', 'FINISHED')),
    CONSTRAINT fk_res_user FOREIGN KEY (user_id) REFERENCES sys_user (user_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_res_lab  FOREIGN KEY (lab_id)  REFERENCES lab (lab_id)       ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '实验室预约表';

-- -----------------------------------------------------------------------------
-- 8. reservation_device  预约设备联系表（M:N，带数量属性）
--    同一次预约可申请借用多台设备，故为"带属性的联系"，必须独立成表。
-- -----------------------------------------------------------------------------
DROP TABLE IF EXISTS reservation_device;
CREATE TABLE reservation_device (
    reservation_id BIGINT   NOT NULL COMMENT '预约ID',
    device_id      BIGINT   NOT NULL COMMENT '设备ID',
    quantity       SMALLINT NOT NULL DEFAULT 1 COMMENT '借用数量',
    PRIMARY KEY (reservation_id, device_id),
    KEY idx_rd_device (device_id),
    CONSTRAINT ck_rd_qty CHECK (quantity > 0),
    CONSTRAINT fk_rd_reservation FOREIGN KEY (reservation_id) REFERENCES reservation (reservation_id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_rd_device FOREIGN KEY (device_id) REFERENCES device (device_id)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '预约设备联系表';

-- -----------------------------------------------------------------------------
-- 9. approval  审批表
--    reservation_id 唯一：一次预约只保留一条审批结论（重申阅则覆盖原记录），
--    使"通过率"统计的分母天然等于"已审批预约数"，口径无歧义。
-- -----------------------------------------------------------------------------
DROP TABLE IF EXISTS approval;
CREATE TABLE approval (
    approval_id    BIGINT       NOT NULL AUTO_INCREMENT COMMENT '审批ID',
    reservation_id BIGINT       NOT NULL                COMMENT '预约ID',
    approver_id    BIGINT       NOT NULL                COMMENT '审批人',
    decision       VARCHAR(16)  NOT NULL                COMMENT '结论：APPROVED/REJECTED',
    comment        VARCHAR(200) NULL     DEFAULT NULL   COMMENT '审批意见',
    approved_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '审批时间',
    PRIMARY KEY (approval_id),
    UNIQUE KEY uk_approval_res (reservation_id),
    KEY idx_approval_approver (approver_id),
    KEY idx_approval_time (approved_at),
    CONSTRAINT ck_approval_decision CHECK (decision IN ('APPROVED', 'REJECTED')),
    CONSTRAINT fk_approval_res  FOREIGN KEY (reservation_id) REFERENCES reservation (reservation_id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_approval_user FOREIGN KEY (approver_id) REFERENCES sys_user (user_id)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '预约审批表';

-- -----------------------------------------------------------------------------
-- 10. maintenance  报修维护表
--     闭环：REPORTED → PROCESSING → DONE → CLOSED
--     finish_time 与 cost 在结单时填写，CHECK 保证时间不早于报修时间。
-- -----------------------------------------------------------------------------
DROP TABLE IF EXISTS maintenance;
CREATE TABLE maintenance (
    maintenance_id BIGINT       NOT NULL AUTO_INCREMENT COMMENT '维护ID',
    device_id      BIGINT       NOT NULL                COMMENT '报修设备',
    reporter_id    BIGINT       NOT NULL                COMMENT '报修人',
    fault_type     VARCHAR(20)  NOT NULL                COMMENT '故障类型：HARDWARE/SOFTWARE/NETWORK/OTHER',
    fault_desc     VARCHAR(300) NOT NULL                COMMENT '故障描述',
    report_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '报修时间',
    handler_id     BIGINT       NULL     DEFAULT NULL   COMMENT '处理人',
    status         VARCHAR(16)  NOT NULL DEFAULT 'REPORTED' COMMENT '状态：REPORTED/PROCESSING/DONE/CLOSED',
    finish_time    DATETIME     NULL     DEFAULT NULL   COMMENT '完成时间',
    cost           DECIMAL(10, 2) NOT NULL DEFAULT 0.00 COMMENT '维修费用（元）',
    PRIMARY KEY (maintenance_id),
    KEY idx_mt_device (device_id),
    KEY idx_mt_status (status),
    KEY idx_mt_report_time (report_time),
    CONSTRAINT ck_mt_fault  CHECK (fault_type IN ('HARDWARE', 'SOFTWARE', 'NETWORK', 'OTHER')),
    CONSTRAINT ck_mt_status CHECK (status IN ('REPORTED', 'PROCESSING', 'DONE', 'CLOSED')),
    CONSTRAINT ck_mt_cost   CHECK (cost >= 0),
    CONSTRAINT ck_mt_time   CHECK (finish_time IS NULL OR finish_time >= report_time),
    CONSTRAINT fk_mt_device   FOREIGN KEY (device_id)   REFERENCES device (device_id)   ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_mt_reporter FOREIGN KEY (reporter_id) REFERENCES sys_user (user_id)   ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_mt_handler  FOREIGN KEY (handler_id)  REFERENCES sys_user (user_id)   ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '设备报修维护表';

-- -----------------------------------------------------------------------------
-- 11. violation  违规记录表
--     reservation_id 可空：允许记录与具体预约无关的违规（如损坏设备）。
--     记录一经插入，触发器同步累加 sys_user.violation_count。
-- -----------------------------------------------------------------------------
DROP TABLE IF EXISTS violation;
CREATE TABLE violation (
    violation_id   BIGINT       NOT NULL AUTO_INCREMENT COMMENT '违规ID',
    user_id        BIGINT       NOT NULL                COMMENT '违规用户',
    reservation_id BIGINT       NULL     DEFAULT NULL   COMMENT '关联预约（可空）',
    type           VARCHAR(16)  NOT NULL                COMMENT '类型：NO_SHOW/LATE_CANCEL/OVERDUE_RETURN/DAMAGE/OTHER',
    description    VARCHAR(300) NULL     DEFAULT NULL   COMMENT '违规说明',
    points         SMALLINT     NOT NULL DEFAULT 1      COMMENT '扣分',
    recorded_by    BIGINT       NOT NULL                COMMENT '记录人',
    recorded_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录时间',
    PRIMARY KEY (violation_id),
    KEY idx_vio_user (user_id),
    KEY idx_vio_type_time (type, recorded_at),
    CONSTRAINT ck_vio_type   CHECK (type IN ('NO_SHOW', 'LATE_CANCEL', 'OVERDUE_RETURN', 'DAMAGE', 'OTHER')),
    CONSTRAINT ck_vio_points CHECK (points > 0),
    CONSTRAINT fk_vio_user FOREIGN KEY (user_id) REFERENCES sys_user (user_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_vio_res  FOREIGN KEY (reservation_id) REFERENCES reservation (reservation_id)
        ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_vio_recorder FOREIGN KEY (recorded_by) REFERENCES sys_user (user_id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '违规记录表';

-- -----------------------------------------------------------------------------
-- 12. announcement  公告表
-- -----------------------------------------------------------------------------
DROP TABLE IF EXISTS announcement;
CREATE TABLE announcement (
    announcement_id BIGINT       NOT NULL AUTO_INCREMENT COMMENT '公告ID',
    title           VARCHAR(100) NOT NULL                COMMENT '标题',
    content         TEXT         NOT NULL                COMMENT '正文',
    publisher_id    BIGINT       NOT NULL                COMMENT '发布人',
    category        VARCHAR(16)  NOT NULL DEFAULT 'GENERAL' COMMENT '分类：GENERAL/MAINTENANCE/POLICY',
    is_top          TINYINT      NOT NULL DEFAULT 0      COMMENT '是否置顶',
    publish_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发布时间',
    status          TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1发布 0下架',
    PRIMARY KEY (announcement_id),
    KEY idx_ann_time (publish_time),
    KEY idx_ann_status_top (status, is_top),
    CONSTRAINT ck_ann_category CHECK (category IN ('GENERAL', 'MAINTENANCE', 'POLICY')),
    CONSTRAINT ck_ann_top      CHECK (is_top IN (0, 1)),
    CONSTRAINT ck_ann_status   CHECK (status IN (0, 1)),
    CONSTRAINT fk_ann_publisher FOREIGN KEY (publisher_id) REFERENCES sys_user (user_id)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '公告表';

SET FOREIGN_KEY_CHECKS = 1;

-- =============================================================================
--  建库自检：应返回 12 行
-- =============================================================================
SELECT COUNT(*) AS table_count
FROM information_schema.tables
WHERE table_schema = 'lab_reservation' AND table_type = 'BASE TABLE';
