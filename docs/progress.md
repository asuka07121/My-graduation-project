# 开发记录

2026-11-16：用户要求先开发系统，论文暂缓。当前阶段是后端骨架，不是完整毕业设计交付。

- 独立新目录 D:/chatgpt/learning-qa，避免修改已有项目。当前无 Git 仓库，不创建 worktree 或提交。
- 本次直接实施，保留教学说明，后续逐步推进。
- 已核对 Java 17、Maven 3.6.3；Node 18.17.0，Vue 构建工具接入时再核对 Node 要求。
- Spring Boot 3.5.16 要求 Java 17 和 Maven 3.6.3，符合当前环境。来源：https://docs.spring.io/spring-boot/3.5/system-requirements.html
- 初次 Maven 下载受沙箱网络限制，已通过权限请求重试；未修改全局 Maven 设置。
- 红测试：Controller 实现前运行 3 个集成测试，其中健康与科目接口因 404 失败（2 failures，0 errors），未知路径测试通过。
- 绿测试：实现后 `mvn -Dmaven.repo.local=D:/chatgpt/.maven-repository verify -B -ntp` 返回 BUILD SUCCESS，3 tests，0 failures，0 errors；可执行 jar 打包成功。
- 使用临时端口 18080 启动 jar，真实 HTTP 验证健康与四科接口均为 200，UTF-8 中文正常，端口覆盖生效。
- 系统级 Get-NetTCPConnection 诊断被权限限制，未获取监听表；本机绑定由 application.yml 明确设置，真实 HTTP 访问已通过。
- 自查：路径映射、包扫描、UTF-8、无数据库/密钥启动、未知路径 404 均已核对；未进行独立代理审查。JVM 测试输出有 class data sharing 提示，不影响测试结果。
