# 校园实验室预约与设备管理系统

数据库课程设计（第 22 组）。按 **SDD（Spec-Driven Development）** 方式开发：先固化规范与契约，再实现代码，最后用可执行脚本回验。

## 一、技术栈

| 层 | 选型 |
| --- | --- |
| 数据库 | MySQL 8.0.16+（**必须**，5.7 会静默忽略 CHECK 约束） |
| 后端 | Spring Boot 3.5.16、Java 21、MyBatis 3.0.5、Spring Security + JWT（jjwt 0.12.6） |
| 前端 | Vue 3.5、Vue Router 4、Element Plus 2.9、Vite 6 |

## 二、目录结构

```
数据库课程设计/
├── db/                          # 数据库脚本（数据模型唯一事实源）
│   ├── 01-schema.sql            # 12 张表：主键/外键/NOT NULL/CHECK/索引
│   ├── 02-constraints.sql       # 6 个触发器 + 3 个视图
│   ├── 03-seed.sql              # 种子数据（可重复执行，先 TRUNCATE）
│   └── 04-analytics.sql         # 指标口径 M-1~M-4 与 A-1~A-9 分析查询
├── docs/
│   ├── 01-PRD.md                # 需求规格说明书
│   ├── 02-设计文档.md            # 系统设计文档
│   ├── 03-测试文档.md            # 测试文档（含实测结果与缺陷记录）
│   └── api/openapi.yaml         # 接口契约
├── 输出-规范文档/                # 上述三份文档的 docx 成品
├── backend/                     # Spring Boot 后端
├── frontend/                    # Vue3 前端
└── tools/
    ├── md2docx.py               # Markdown → docx（按课程报告格式规范排版）
    ├── api-smoke.py             # 主链路接口测试（49 条）
    ├── api-smoke2.py            # 报修/违规/用户管理测试（31 条）
    └── web-smoke.py             # 前端页面与 /api 代理联通性检查
```

## 三、启动步骤

### 1. 初始化数据库

```bash
mysql -u root -p < db/01-schema.sql
mysql -u root -p < db/02-constraints.sql
mysql -u root -p < db/03-seed.sql
```

`01-schema.sql` 末尾会输出 `table_count = 12`，`03-seed.sql` 可重复执行（会先清空全部表）。

### 2. 启动后端

启动前为当前部署设置 `JWT_SECRET`。使用随机生成的至少 32 字节密钥，并让同一部署的实例共享该密钥。轮换密钥后，用户需重新登录。

```powershell
$env:JWT_SECRET = [Convert]::ToHexString([System.Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
```

上面的命令适用于 PowerShell 7。生成一次后将密钥保存在部署环境的密钥配置中，后续启动使用已配置的值。

```bash
cd backend
# 数据库口令不是 123456 时，通过环境变量覆盖
# DB_USERNAME=root DB_PASSWORD=你的口令 \
mvn clean package -DskipTests
java -jar target/lab-reservation-1.0.0.jar --server.port=8090
```

默认连接 `localhost:3306/lab_reservation`，账号由 `application.yml` 中的 `DB_USERNAME` / `DB_PASSWORD` 占位符读取（默认 `root` / `123456`）。

已有数据库升级时，备份后只需重新执行 `db/02-constraints.sql` 来更新触发器和视图。`01-schema.sql` 和 `03-seed.sql` 用于初始化和演示数据重置。

### 3. 启动前端

```bash
cd frontend
npm install
npm run dev          # http://localhost:5173，/api 自动代理到 8090
npm run build        # 产物在 dist/，可交给 Nginx 托管
```

## 四、演示账号

密码统一为 `Lab@123456`（BCrypt cost=10 存储，库中不存明文）。

| 账号 | 角色 | 可见功能 |
| --- | --- | --- |
| `s_lipeng` | 学生 | 查实验室/时段、提交与取消本人预约、报修、查本人违规 |
| `t_liuwei` | 教师 | 学生权限 + 预约整间实验室 |
| `labadmin1` | 实验室管理员 | 审批、维护所辖实验室与设备、派单结单、记录违规 |
| `admin` | 系统管理员 | 全部功能 + 用户与角色管理 + 公告发布 |

`labadmin1` 管辖 A301/A302/A401/C302，`labadmin2` 管辖 B201/B205/C101/D103 —— 用于演示**数据级越权拦截**。

## 五、验证脚本

后端与前端都启动后：

```bash
python tools/api-smoke.py  http://localhost:8090    # 期望 49/49
python tools/api-smoke2.py http://localhost:8090    # 期望 31/31
python tools/web-smoke.py                           # 前端页面 + 代理联通
```

两个接口脚本会打印每条用例的「预期 / 实际」以及失败明细，并写出 `smoke-report.txt`。注意 `api-smoke2.py` 会写入测试账号与报修工单，**跑完建议重跑一次 `db/03-seed.sql` 复位**。

## 六、设计要点（详见 `docs/02-设计文档.md`）

1. **时段时间模型**：一天固定 6 个两小时时段，预约区间为**闭区间** `[start_slot, end_slot]`。曾因误用半开区间导致第 6 时段（19:00-21:00）永远无法预约，见测试文档 BUG-01。
2. **两层并发防线**：应用层 `SELECT ... FOR UPDATE` 锁实验室行做冲突判定，触发器再复检一次；实测 20 线程抢同一时段，仅 1 单成功。
3. **规则只在数据库兜底一次**：BR-01~BR-12 的最终判定点在触发器中，应用层做的是"提前给出友好提示"。触发器用 `SIGNAL SQLSTATE '45000'` + `BR-xx` 前缀，应用层解析前缀映射为业务错误码，使两条路径对外表现一致。
4. **三级权限**：认证（JWT）→ 功能级（角色）→ 数据级（`lab.manager_id == 当前用户`）。错误码区分 `40301`（无权访问该功能）与 `40302`（无权操作该数据）。
5. **统计口径显式定义**：分子分母写在 PRD 6.9 与 `db/04-analytics.sql` 注释里，接口返回值与手写 SQL 在同一快照上可为 0 误差。

## 七、已知限制

- 前端仅完成"构建通过 + 接口联通"级别验证，**未做浏览器端视觉与交互回归**（本机无可用的无头浏览器环境）。
- 令牌黑名单为**单机内存实现**，多实例部署需替换为 Redis；重启后已注销令牌会重新可用。
- 预约冲突检测以实验室为粒度（整间实验室互斥），未实现按座位/工位细分。
