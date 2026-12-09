# 协同填报系统

一个「总公司发起 → 分公司填报 → 汇总合并」的协同数据填报系统。

## 技术栈

- **后端**：Spring Boot 2.7 + Spring Security(JWT) + Spring Data JPA + H2 数据库 + Apache POI
- **前端**：Vue 3 + Vite + Element Plus + Pinia + Vue Router
- **填报组件**：内置「仿多维表格」在线填报组件（支持动态增行列），并预留 Teable 接入接口

## 功能

| 角色 | 功能 |
|------|------|
| 总公司管理员 | 发起填报任务、上传 Excel 模板、从分公司人员中选人、设定填报时间、下发任务、查看提报进度（已提报 X 人 / 未提报 X 人）、批量勾选合并下载 |
| 分公司人员 | 登录查看被下发的任务、下载模板、在线填报或上传填写好的 Excel、提交填报 |

## 目录结构

```
collab-report/
├── backend/          # Spring Boot 后端
│   ├── src/main/java/com/collab/
│   │   ├── entity/       # 实体
│   │   ├── repository/   # 数据访问
│   │   ├── service/      # 业务逻辑
│   │   ├── controller/   # REST 接口
│   │   ├── security/     # JWT 安全
│   │   ├── config/       # 配置与种子数据
│   │   └── util/         # Excel 工具
│   └── pom.xml
└── frontend/         # Vue 3 前端
    └── src/
        ├── views/        # 页面
        ├── api/          # 接口封装
        ├── stores/       # 状态管理
        └── router/       # 路由
```

## 启动方式

### 1. 启动后端

环境要求：JDK 17（已内置 Maven Wrapper，无需单独安装 Maven）

```bash
cd backend
# Windows
mvnw.cmd spring-boot:run
# Linux / macOS
./mvnw spring-boot:run
```

后端启动后监听 `http://localhost:8090`，接口前缀 `/api`。

### 2. 启动前端

环境要求：Node.js 18+

```bash
cd frontend
npm install
npm run dev
```

前端启动后访问 `http://localhost:5173`（已配置代理转发 `/api` 到后端 8090）。

## 默认账号

| 角色 | 用户名 | 密码 |
|------|--------|------|
| 总公司管理员 | admin | admin123 |
| 北京分公司填报员 | bj01 | 123456 |
| 北京分公司填报员 | bj02 | 123456 |
| 上海分公司填报员 | sh01 | 123456 |
| 广州分公司填报员 | gz01 | 123456 |

## 主要接口

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | /api/auth/login | 登录 |
| GET | /api/me | 当前用户信息 |
| POST | /api/tasks | 创建任务（multipart：name/description/startTime/deadline/assigneeUserIds/file） |
| GET | /api/tasks | 任务列表 |
| GET | /api/tasks/{id} | 任务详情（含提报进度） |
| POST | /api/tasks/{id}/submit | 分公司提交填报（multipart：file） |
| POST | /api/tasks/{id}/merge | 批量合并下载（body：assignee id 数组） |
| GET | /api/tasks/{id}/template | 下载模板 |
| GET | /api/tasks/branch-users | 分公司人员列表 |

## 关于 Teable 接入

本系统默认使用内置的「仿多维表格」在线填报组件（`TaskFill.vue`），支持动态增行列、直接填写后提交。如需对接开源 Teable 多维表格：

1. 单独部署 Teable 服务（Node.js），获得其访问地址；
2. 在 `TaskFill.vue` 中通过 iframe 嵌入 Teable 的表格视图，或在 `api/index.js` 中对接 Teable 的 REST API；
3. 保持后端 `/tasks/{id}/submit` 接口不变，将 Teable 导出的数据/文件作为提交内容上传即可。

## 数据库

使用 H2 文件数据库（`backend/data/collab-report`），`application.yml` 中 `ddl-auto: update` 会自动建表，启动时自动写入种子数据（默认账号与分公司）。

如需切换 MySQL，修改 `application.yml` 的 `spring.datasource` 配置，并将 `pom.xml` 中 H2 依赖替换为 MySQL 驱动即可。

## 生产环境注意事项

- 修改 `application.yml` 中的 `app.jwt.secret` 为随机长字符串；
- 关闭 H2 控制台（`spring.h2.console.enabled: false`）；
- 建议将数据库切换为 MySQL/PostgreSQL。

## 部署到互联网

本项目已改造成「前后端一体」打包（前端 `dist` 打进后端 jar，一个进程即可运行）。

- **部署到 Render 免费平台**：见 [DEPLOY.md](./DEPLOY.md)，分步教你一键发布，生成同事可访问的公网地址。
- **本地一键打包**：
  ```bash
  cd backend
  mvnw.cmd -DskipTests -Dskip.frontend=true package
  java -jar target/collab-report-backend-1.0.0.jar
  ```
  浏览器访问 `http://localhost:8090`。
