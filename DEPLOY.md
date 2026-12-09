# 部署到 Render（免费）— 分步指南

本文档教你把这个「协同填报系统」发布到互联网，让同事通过浏览器访问。

## 一、前提说明（重要）

- 本系统已改造成「**前后端一体**」：前端页面打进后端 jar，**只需部署一个服务**。
- 数据库使用 **H2 文件库**，数据保存在 `/app/data` 目录。
- 免费方案的数据持久性说明：Render **免费版的磁盘（disk）不是持久的**，服务休眠或重新部署时，已填写的任务数据可能会丢失。**建议只用于试用/演示**。若要长期正式使用，请换云数据库（见文末「进阶」）。

## 二、部署前准备

1. 注册 [Render](https://render.com) 账号（支持 GitHub 登录，免费）。
2. 把本项目代码推送到你自己的 **GitHub 仓库**（Render 通过 GitHub 自动构建部署）。

推送代码到 GitHub（在你的项目目录执行）：

```bash
cd collab-report
git init
git add .
git commit -m "协同填报系统：前后端一体打包，支持 Render 部署"
# 在 GitHub 新建一个空仓库后：
git remote add origin https://github.com/你的用户名/collab-report.git
git push -u origin main
```

## 三、在 Render 创建服务（推荐：BluePrint 一键部署）

1. 登录 Render，进入 Dashboard，点击 **New +** → **Blueprint**。
2. 选择你的 GitHub 仓库 `collab-report`。
3. Render 会自动识别仓库根目录的 `render.yaml`，点击 **Apply**。
4. 等待构建完成（约 5~10 分钟，首次需下载依赖）。
5. 部署完成后，Render 会给你一个地址，形如：
   ```
   https://collab-report.onrender.com
   ```
   这就是同事访问的网址。

## 四、部署后配置（必须做）

1. 进入服务 Settings → **Environment**，确认以下环境变量已设置（`render.yaml` 已自动生成大部分）：
   - `SPRING_PROFILES_ACTIVE` = `prod`
   - `JWT_SECRET`：Render 已用 `generateValue` 自动生成随机密钥（安全）
2. **磁盘**：确认 Settings 里有挂载的 disk `collab-data`（1GB），路径 `/app/data`。免费版磁盘存在「休眠丢失」风险，请知悉。

## 五、给同事的账号

系统内置以下账号，直接发给同事即可：

| 角色 | 用户名 | 密码 |
|------|--------|------|
| 总公司管理员 | admin | admin123 |
| 北京分公司填报员 | bj01 | 123456 |
| 北京分公司填报员 | bj02 | 123456 |
| 上海分公司填报员 | sh01 | 123456 |
| 广州分公司填报员 | gz01 | 123456 |

> ⚠️ 正式使用前，请务必修改默认密码（可在代码 `DataInitializer.java` 中调整，或后续加修改密码功能）。

## 六、访问验证

部署完成后，用浏览器打开 `https://collab-report.onrender.com`：

1. 页面能正常显示登录页 → ✅ 前端托管成功
2. 用 `admin/admin123` 登录 → ✅ 接口 `/api/auth/login` 正常
3. 能创建任务、分公司能填报、能合并下载 → ✅ 全流程正常

## 七、常见问题

**Q：访问很慢 / 首次加载超时？**
Render 免费版服务空闲时会「休眠」，首次访问需几十秒唤醒。属正常现象。

**Q：重新部署后数据没了？**
免费版磁盘不持久，属已知限制。要保留数据请参考「进阶」换云数据库。

**Q：想绑定自己的域名？**
Render 免费版支持绑定自定义域名（Settings → Custom Domains），需要你有自己的域名并配置 CNAME。

## 八、进阶：让数据永久保存（可选，推荐正式使用）

免费方案数据会丢，若想长期正式用，建议把 H2 换成免费云 PostgreSQL：

1. 注册 [Neon](https://neon.tech)（免费 PostgreSQL）或 [Supabase](https://supabase.com)（免费）。
2. 拿到数据库连接串。
3. 修改 `backend/src/main/resources/application-prod.yml` 的 `spring.datasource` 为 PostgreSQL，并在 `pom.xml` 加入 PostgreSQL 驱动依赖。
4. 重新部署即可，数据永久保存在云端。

---

## 附：本地重新打包验证（供你自查）

```bash
cd collab-report/backend
# Windows
mvnw.cmd -DskipTests -Dskip.frontend=true package
# 运行
java -jar target/collab-report-backend-1.0.0.jar
```

浏览器访问 `http://localhost:8080` 即可看到完整系统（前后端一体）。
