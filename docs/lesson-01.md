# 第一课：跑通后端与科目目录

本课目标：能启动项目，访问两个真实接口，并能解释请求如何变成 JSON。当前没有接入 AI。

## 1. 项目结构

```text
backend/
  pom.xml                         Maven 依赖与构建配置
  src/main/java/com/learningqa/
    LearningQaApplication.java    启动入口
    system/SystemController.java 基础接口
  src/main/resources/
    application.yml              端口、服务名配置
  src/test/java/com/learningqa/
    ApiIntegrationTest.java      集成测试
```

`spring-boot-starter-web` 引入 Spring MVC、内嵌 Tomcat 和 JSON 序列化支持。启动 main 方法后，Spring 建立应用上下文并启动 Web 服务。

`@SpringBootApplication` 会扫描当前包及子包中的组件，所以 Controller 放在 `com.learningqa` 下面。放到不相关的包，默认扫描不到。

## 2. 请求经过什么

浏览器请求 `GET /api/courses`，内嵌 Tomcat 接收 HTTP 请求，Spring MVC 根据注解找到 Controller 方法，方法返回 Java 对象，Jackson 将其序列化为 JSON，浏览器收到 HTTP 200 和响应体。

`@RestController` 表示返回值写入响应体；`@RequestMapping("/api")` 定义公共路径；`@GetMapping("/courses")` 将 GET 请求映射到具体方法。

Java 17 的 `record` 适合表示简单响应数据，自带构造方法和访问器。此处 `Course` 是接口响应，不是数据库实体。

四门科目使用 DS、CO、OS、CN 作为稳定代码。中文名负责展示，代码用于后续资料关联。以后调整展示名称不必修改已有资料的科目标识。

## 3. 为什么现在没有 Service 和 Mapper

当前只返回固定科目目录，没有业务规则、没有数据库访问，所以 Controller 足够。加入文档归属、资料处理等逻辑时再增加 Service，持久化时再增加 Mapper，各层承担实际职责。

## 4. 亲手验收

1. 按 README 启动后端。
2. 浏览器访问 `/api/health`，应看到 `{"status":"UP"}`。这里仅代表基础服务可响应，不代表模型或数据库可用。
3. 访问 `/api/courses`，应看到四门科目的代码和中文名称。
4. 访问 `/api/does-not-exist`，应得到 404。
5. 阅读测试，理解为何测试同时检查 HTTP 状态、JSON 和中文课程名。

完成后尝试用自己的话解释：`@RestController` 为什么能返回 JSON？科目代码和中文名称分别有什么作用？

下一课将讨论资料元数据：文件名、科目、所有者、上传时间、处理状态分别如何保存；再实现上传与列表。
