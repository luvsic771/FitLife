# 23-JWT异常检查报告

## 一、当前依赖情况
- **pom.xml**：使用 `io.jsonwebtoken:jjwt` 单一依赖，版本由 `${jwt.version}` 控制
- **实际版本**：jjwt-0.9.1（从日志显示）
- **JDK**：17

## 二、JwtUtil 实现情况
- 使用 `Jwts.builder()` 和 `Jwts.parser()`（0.9.1 API）
- `generateToken` 使用 `signWith(SignatureAlgorithm.HS256, secret)`
- `parseToken` 使用 `parser().setSigningKey().parseClaimsJws()`
- 存在 `javax.xml.bind.DatatypeConverter` 依赖（JDK 8 内置，JDK 9+ 移除）

## 三、异常根因
`java.lang.ClassNotFoundException: javax.xml.bind.DatatypeConverter`
- JDK 11+ 移除了 JAXB API
- JDK 17 完全移除
- jjwt 0.9.1 内部使用 `javax.xml.bind.DatatypeConverter` 进行 Base64 编码
- 导致 `generateToken` 抛出异常，进而导致登录接口返回 500

## 四、预计需要修改的文件
- `backend/pom.xml`（依赖升级或添加 JAXB）
- `backend/src/main/java/com/fitness/utils/JwtUtil.java`（API 调整）

## 五、推荐修复方案

### 方案A：升级到 JJWT 0.11.5（推荐）
**优点**：
- 原生支持 JDK 17
- 更安全的 API
- 不依赖 JAXB

**依赖调整**：
```xml
<dependency>
    <groupId>io.jsonwebtoken</groupId>
    <artifactId>jjwt-api</artifactId>
    <version>0.11.5</version>
</dependency>
<dependency>
    <groupId>io.jsonwebtoken</groupId>
    <artifactId>jjwt-impl</artifactId>
    <version>0.11.5</version>
    <scope>runtime</scope>
</dependency>
<dependency>
    <groupId>io.jsonwebtoken</groupId>
    <artifactId>jjwt-jackson</artifactId>
    <version>0.11.5</version>
    <scope>runtime</scope>
</dependency>
```

**API 调整**：
- `signWith(SignatureAlgorithm.HS256, key)` -> `signWith(key, SignatureAlgorithm.HS256)`
- 密钥需要是 `Key` 对象，建议使用 `Keys.hmacShaKeyFor()`
- `parser()` -> `parserBuilder().build()`

### 方案B：添加 JAXB 依赖（临时方案）
添加 `jakarta.xml.bind:jakarta.xml.bind-api` 和 `org.glassfish.jaxb:jaxb-runtime`

**缺点**：不推荐，临时解决方案

## 六、可能影响的其他代码
- `JwtUtil` 中所有使用 JJWT API 的地方
- 可能影响 Token 解析逻辑
- 密钥长度需要 >= 256 bits（32 字节）

## 七、修复后需要进行的测试
1. Maven 编译
2. 后端启动
3. 用户登录测试
4. Token 生成和解析测试
5. JWT 拦截器测试
6. 前端登录联调测试

## 建议
**推荐使用方案A（升级到 0.11.5）**，这是最适合 JDK 17 的解决方案。
