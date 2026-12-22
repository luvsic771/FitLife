# 24-JWT异常修复报告

## 一、修改文件及内容
1. **backend/pom.xml**
   - 移除 `io.jsonwebtoken:jjwt`（单一依赖）
   - 添加 `jjwt-api:0.11.5`、`jjwt-impl:0.11.5`（runtime）、`jjwt-jackson:0.11.5`（runtime）

2. **backend/src/main/java/com/fitness/utils/JwtUtil.java**
   - 升级到 jjwt 0.11.5 API
   - 使用 `Keys.hmacShaKeyFor()` 创建密钥
   - 使用 `signWith(key, SignatureAlgorithm.HS256)` 生成 Token
   - 使用 `parserBuilder().setSigningKey(key).build()` 解析 Token
   - 保持 Claims、过期时间语义不变

## 二、依赖升级情况
- 从 jjwt 0.9.1 升级到 jjwt 0.11.5（三个模块）
- 无新旧版本同时存在

## 三、密钥长度检查结果
- 使用 `Keys.hmacShaKeyFor()`，需密钥 >= 256 bits（32 字节）
- 未修改现有密钥配置，未输出密钥原文
- 具体长度需运行时验证（如不足会抛出异常）

## 四、Maven 编译结果
- **命令**：`mvn clean compile -DskipTests`
- **结果**：**BUILD SUCCESS**

## 五、仍需人工联调验证的事项
1. 重启后端应用
2. 测试用户登录（验证 JWT 生成成功）
3. 测试 Token 解析和拦截器
4. 测试前端登录联调
5. 检查密钥长度是否满足 0.11.5 要求（如失败需调整密钥）
