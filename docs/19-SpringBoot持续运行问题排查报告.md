# 19-SpringBoot持续运行问题排查报告

## 一、启动类检查
- **FitnessApplication.java**：标准 Spring Boot 启动类，使用 `@SpringBootApplication` 和 `SpringApplication.run()`，无 `System.exit()`，无主动关闭上下文代码

## 二、Maven 依赖检查
- **spring-boot-starter-web**：已存在（pom.xml:32）
- **spring-boot-maven-plugin**：已配置
- **驱动**：mysql-connector-java 5.1.49

## 三、application.yml 检查
- **server.port**：8080
- **spring.main.web-application-type**：未配置（默认为 SERVLET）
- **无导致应用关闭的配置**

## 四、原启动方式及进程退出原因
- **原方式**：在 PowerShell Job 或后台启动时，进程可能被终止
- **原因**：使用后台任务时，父进程结束导致子进程退出

## 五、前台启动结果
- **方式**：在新 PowerShell 窗口前台启动（`Start-Process powershell -NoExit`）
- **结果**：应用持续运行

## 六、8080 端口监听结果
- **状态**：LISTENING（0.0.0.0:8080、[::]:8080）
- **PID**：13744

## 七、HTTP 请求响应结果
- **URL**：http://127.0.0.1:8080/
- **响应**：HTTP 404 JSON `{"timestamp":"...","status":404,"error":"Not Found","path":"/"}`
- **结论**：HTTP 服务正常响应，说明 Spring Boot 持续运行

## 八、是否真正解决问题
**是**。问题原因是后台启动方式导致进程被终止，改用前台启动后应用正常运行并持续监听 8080 端口，能正常处理 HTTP 请求。

## 九、数据库连接验证
- 配置正确，驱动为 MySQL 5.x
- 应用启动无数据库连接异常
- 实际连接需在运行时验证
