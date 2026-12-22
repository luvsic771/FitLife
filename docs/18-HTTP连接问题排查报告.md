# 18-HTTP连接问题排查报告

## 一、进程与端口
- **PID**：13792（java.exe）- 已退出
- **端口监听**：netstat 无 8080 记录，Test-NetConnection 失败，curl 连接拒绝
- **日志状态**：显示 Tomcat started 和 Started FitnessApplication，但进程已结束

## 二、HTTP 测试结果
- **http://127.0.0.1:8080/**：连接拒绝（Connection refused）
- **http://localhost:8080/**：连接拒绝
- **结论**：服务在启动日志显示成功后立即退出

## 三、Spring Boot 日志分析
日志显示：
```
Tomcat started on port(s): 8080 (http) with context path ''
Started FitnessApplication in 1.516 seconds (JVM running for 1.74)
```
但之后无运行日志，进程消失，说明应用在启动完成后异常退出或主线程结束。

## 四、可能原因
1. 应用启动后没有阻塞主线程（某些配置导致立即退出）
2. 存在启动后执行的任务导致异常退出
3. 可能使用了 spring-boot-starter-web 但缺少某些配置
4. 进程在后台运行时被清理

## 五、修复建议
建议使用 `mvn spring-boot:run` 保持前台运行，或打包为 jar 并保持进程运行。也可检查是否有 `System.exit()` 调用。

## 六、数据库验证
未进行（HTTP 服务未正常运行）

## 七、结论
Spring Boot 应用启动后立即退出，导致端口监听不存在。需要重新启动并观察完整运行日志。
