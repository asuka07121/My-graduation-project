# Backend Foundation Implementation Plan

> **For agentic workers:** Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox syntax for tracking.

**Goal:** 跑通独立 Spring Boot 后端及两个基础接口。

**Architecture:** 单体 REST 后端，按功能包组织。静态科目目录不连接数据库；未来文档用科目代码关联。

**Tech Stack:** Java 17, Spring Boot 3.5.16, Maven, JUnit, MockMvc.

**Spec:** ../../design.md

## Global Constraints

- 本次仅基础接口，不声称已完成问答。
- 独立目录，不修改其他项目；当前新目录无 Git 历史，不创建 worktree 或提交。
- 用户要求先做系统；在当前会话直接实施，无额外审批环节。

## Review Focus

- 默认绑定本机，端口可覆盖。
- UTF-8 中文课程名无乱码。
- 课程代码唯一，供未来业务关联。
- 未知路径不可误报为成功。
- 不需要数据库、密钥也能启动。

### Task 1: 后端基础与课程目录

**Files:** backend/pom.xml; backend/src/main/java/com/learningqa/LearningQaApplication.java; backend/src/main/java/com/learningqa/system/SystemController.java; backend/src/main/resources/application.yml; backend/src/test/java/com/learningqa/ApiIntegrationTest.java

**Interfaces:** GET /api/health → {status:"UP"}; GET /api/courses → [{code,name}]，顺序 DS/CO/OS/CN。

- [x] 创建 Maven 配置、启动类与真实应用集成测试；健康接口应为 200、JSON status UP；课程代码和中文名称应准确且有四条；未知路径应为 404。
- [x] 运行 mvn test，确认缺少接口时断言失败。
- [x] 实现接口与监听配置，保持业务代码最小。
- [x] 运行 mvn verify，要求测试全绿且可执行 jar 打包成功。
- [x] 启动 jar，通过真实 HTTP 验证两个接口并停止本次服务。
- [x] 编写启动说明和第一课，记录实际验证结果。
