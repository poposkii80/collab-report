# ============ 阶段 1：构建前端 ============
FROM node:18-alpine AS frontend-build
WORKDIR /app/frontend
COPY frontend/package*.json ./
RUN npm install
COPY frontend/ ./
RUN npm run build

# ============ 阶段 2：构建后端 jar ============
FROM maven:3.9-eclipse-temurin-17 AS backend-build
WORKDIR /app
# 先复制 pom 以利用缓存
COPY backend/pom.xml ./backend/pom.xml
COPY backend/src ./backend/src
# 复制前端构建产物，供 maven-resources-plugin 打包进 static
COPY --from=frontend-build /app/frontend/dist ./frontend/dist
# 跳过 frontend-maven-plugin（前端已构建完成），直接打包
RUN cd backend && mvn -q -DskipTests \
    -Dskip.frontend=true \
    package

# ============ 阶段 3：运行时 ============
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=backend-build /app/backend/target/*.jar app.jar

# 数据目录（H2 数据库 + 上传文件）
VOLUME /app/data

ENV JAVA_OPTS="-Xmx512m"
ENV SPRING_PROFILES_ACTIVE=prod

EXPOSE 8080
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
