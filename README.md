# Snail

## What it is

Snail is a Java framework for scheduling and running jobs. Services send jobs over HTTP. Snail saves them in PostgreSQL and runs them at the scheduled time.

Each app runs one type of job, has its own database and can run in many instances.

Snail is built on Java 25 and [Helidon MP](https://helidon.io).

## When to use it

When multiple services schedule jobs of the same type. For example, orders, billing and support all send letters through one letters app.

## When not to use it

When only one service schedules the jobs. Keeping them in the database of that service is simpler, and the job and other data are saved in one transaction.

Snail is also not made for:

- jobs longer than 30 seconds, the default timeout
- repeating jobs, like cron
- jobs that must run in exact order

## How to use it

These steps create a new app. See [examples/letters-app](examples/letters-app) for a full example.

### 1. Create a Maven project

Requires JDK 25 and Maven 3.10.3 or newer. `snail-parent` adds the dependencies and packages the app.

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>dev.factoids</groupId>
    <artifactId>snail-parent</artifactId>
    <version>1.0</version>
    <relativePath/>
  </parent>

  <groupId>com.example</groupId>
  <artifactId>my-app</artifactId>
  <version>1.0-SNAPSHOT</version>
  <url/>

  <scm>
    <connection/>
    <developerConnection/>
    <tag/>
    <url/>
  </scm>
</project>
```

`url` and `scm` can be empty, but not left out. Otherwise they are inherited from Snail and the build fails.

`src/main/resources/META-INF/beans.xml` enables CDI for the app:

```xml
<beans xmlns="https://jakarta.ee/xml/ns/jakartaee"/>
```

`Worker`, `Validator`, `UserMapper` and `Authorizer` are all required. The app does not start without them.

### 2. Write the worker

`Worker` runs the job. The payload can be any JSON.

```java
public record MyPayload(String name) {}
```

```java
@ApplicationScoped
public class MyWorker implements Worker {

  private static final Logger logger =
      LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());

  private final ObjectMapper mapper;
  private final String greeting;

  @Inject
  public MyWorker(ObjectMapper mapper, @ConfigProperty(name = "my.greeting") String greeting) {
    this.mapper = mapper;
    this.greeting = greeting;
  }

  @Override
  public void execute(Job job) {
    MyPayload payload = mapper.convertValue(job.payload(), MyPayload.class);
    logger.info("{} {}", greeting, payload.name());
  }
}
```

`ObjectMapper` comes from Snail, `my.greeting` from the config in step 5.

- When `execute` returns, the job is completed.
- When it throws `RetryableException`, the job runs again after the given delay.
- When it throws anything else, the job fails and is not retried.

```java
throw new RetryableException("service is busy", Duration.ofMinutes(5));
```

A job also runs again after a timeout or a crash, so `execute` must be idempotent. `job.id()` is the same in every attempt.

### 3. Write the validator

`Validator` rejects bad payloads before the job is saved.

```java
@ApplicationScoped
public class MyValidator implements Validator {

  @Override
  public void validate(JsonNode payload) {
    ApiValidator.notEmpty(payload.path("name").asText(), "name must not be empty");
  }
}
```

`ApiValidator` throws `BadRequestException`, which returns 400.

### 4. Write the user mapper and the authorizer

Snail verifies the JWT of every request. `UserMapper` turns its claims into a `User`. The user id is added to the logs.

```java
@ApplicationScoped
public class MyUserMapper implements UserMapper {

  @Override
  public User map(JsonNode claims) {
    Set<String> roles = new HashSet<>();
    claims.path("roles").forEach(role -> roles.add(role.asText()));
    return new User(claims.path("sub").asText(), roles);
  }
}
```

`Authorizer` decides who can send and read jobs. `ForbiddenException` returns 403.

```java
@ApplicationScoped
public class MyAuthorizer implements Authorizer {

  @Override
  public void authorize(User user) {
    if (!user.roles().contains("jobs:write")) {
      throw new ForbiddenException("jobs:write role required");
    }
  }
}
```

### 5. Add the config

`src/main/resources/META-INF/microprofile-config.properties`:

```properties
my.greeting=Hello
snail.app.name=my-app
snail.db.url=jdbc:postgresql://localhost:5432/my_app
snail.db.user=my_app
snail.db.password=passw0rd
mp.jwt.verify.issuer=https://login.example.com/
mp.jwt.verify.publickey.location=https://login.example.com/.well-known/jwks.json
```

- `snail.app.name` names the threads and the database connections.
- `mp.jwt.verify.issuer` must match `iss` in the tokens.
- `mp.jwt.verify.publickey.location` is the JWKS URL of the identity provider, or a PEM file.

In production, set `SNAIL_DB_URL` and `SNAIL_DB_PASSWORD` as environment variables. See [Config options](#config-options) for the rest.

### 6. Set up logging

`src/main/resources/logback.xml`, with the package of the app instead of `com.example`:

```xml
<configuration>
  <appender name="stdout" class="ch.qos.logback.core.ConsoleAppender">
    <encoder>
      <pattern>%date{ISO8601} %level %X %logger{10} - %kvp %msg%n</pattern>
    </encoder>
  </appender>
  <logger name="dev.factoids.snail" level="info"/>
  <logger name="com.example" level="info"/>
  <root level="warn">
    <appender-ref ref="stdout"/>
  </root>
</configuration>
```

`%X` prints the request, user and job ids. Without this file Logback logs at debug level.

### 7. Create the database

Each app needs its own database. Snail creates the tables at startup, so the user must own the database.

```sql
create user my_app password 'passw0rd';
create database my_app owner my_app;
```

### 8. Build and run the app

```bash
mvn clean package
java -jar target/my-app.jar
```

To deploy, copy `target/my-app.tar.gz`. It has everything except Java.

```bash
tar -xzf my-app.tar.gz
my-app/bin/run
```

Java options go in `JDK_JAVA_OPTIONS`, for example `-Xmx512m`.

### 9. Send a job

`TOKEN` is a JWT from the identity provider.

```bash
curl http://localhost:8080/api/v1/jobs \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: 01jg3zk7v9m2qx4t8w6r5n0cbd" \
  -d @- <<EOF
{
  "scheduled_at": "$(date -u +%Y-%m-%dT%H:%M:%SZ)",
  "payload": {"name": "Coco"}
}
EOF
```

```json
{"job_id":1}
```

- `scheduled_at` can be up to one month from now.
- `Idempotency-Key` makes it safe to repeat a request. The same key returns 409 and the id of the first job. It has 26 characters, lower case letters and digits.

### 10. Check the job

```bash
curl http://localhost:8080/api/v1/jobs/1 -H "Authorization: Bearer $TOKEN"
```

```json
{
  "job_id": 1,
  "status": "completed",
  "attempt": 1,
  "scheduled_at": null,
  "started_at": "2026-12-31T10:43:08.870069Z",
  "finished_at": "2026-12-31T10:43:08.881938Z",
  "error": null
}
```

`status` is `waiting`, `in_progress`, `completed` or `failed`. `error` has the exception of a failed job. Snail never deletes jobs.

### 11. Monitor the app

Port 8081 has no authentication, so do not make it public.

- `/health/live`: the app is running
- `/health/ready`: the app can connect to the database
- `/metrics`: Prometheus metrics, job metrics start with `snail_`

`EventListener` receives events, such as failed jobs and timeouts. By default, they are logged, for example `event=job_failed job_id=1 attempt=1`.

An implementation with `@Alternative`, `@Priority(1)` and `@ApplicationScoped` replaces the default. It can extend `EventListener.Logging` to keep the logs. It must not throw, because an exception can stop the app from running jobs.

## Config options

Set in `microprofile-config.properties` or as environment variables, which take precedence. For example, `snail.db.password` is `SNAIL_DB_PASSWORD`.

Any [Helidon option](https://helidon.io/docs/v4/config/config_reference) works too, for example `server.host`.

| Name | Default | Description |
| --- | --- | --- |
| `snail.app.name` | required | Name of the app |
| `snail.parallelism` | `4` | Jobs running at the same time in one instance. `0` only accepts jobs |
| `snail.poll-interval` | `PT2S` | Delay between checks for new jobs |
| `snail.job-timeout` | `PT30S` | Maximum time for one attempt |
| `snail.max-attempts` | `5` | Maximum number of attempts |
| `snail.db.url` | `jdbc:postgresql://localhost:5432/app` | Database URL |
| `snail.db.user` | required | Database user |
| `snail.db.password` | required | Database password |
| `snail.db.pool-size` | `3` | Maximum number of connections |
| `snail.db.connection-timeout` | `PT1S` | Maximum wait for a connection |
| `snail.db.validation-timeout` | `PT2S` | Maximum wait for a connection test |
| `snail.db.socket-timeout` | `PT10S` | Maximum wait for a response from the database |
| `snail.db.tcp-keep-alive` | `true` | Enable TCP keepalive |
| `snail.db.ssl` | `false` | Use SSL and verify the server certificate |
| `snail.db.migrate` | `true` | Create and update the tables at startup |
| `snail.db.hikari.*` | | Any [HikariCP](https://github.com/brettwooldridge/HikariCP) property, only in the file |
| `snail.db.driver.*` | | Any [PostgreSQL driver](https://jdbc.postgresql.org/documentation/use/) property, only in the file |
| `server.port` | `8080` | API port |
| `server.max-payload-size` | `1048576` | Maximum request size in bytes |
| `server.sockets.admin.port` | `8081` | Port for health checks and metrics |
| `mp.jwt.verify.issuer` | | Expected `iss` in the tokens |
| `mp.jwt.verify.publickey.location` | | JWKS URL or PEM file. Loaded once, so a key change needs a restart |

Durations are in ISO 8601 format, for example `PT30S`.
