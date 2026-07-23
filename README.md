# GhostWork Dashboard Spring

GhostWork Dashboard Spring adds a visual dashboard to Spring Boot applications that already use GhostWork.

It exposes:

* `/ghostwork/` - browser dashboard
* `/ghostwork/api/report` - JSON report API

## Installation

```xml
<dependency>
    <groupId>io.github.nikitoo0os</groupId>
    <artifactId>ghostwork-dashboard-spring</artifactId>
    <version>0.2.0</version>
</dependency>
```

The application must provide a `GhostWork` bean:

```java
@Bean
GhostWork ghostWork(ExecutorService executorService) {
    return GhostWork.create(executorService);
}
```

Then open:

```text
http://localhost:8080/ghostwork/
```

## Configuration

```yaml
ghostwork:
  dashboard:
    enabled: true
    default-stuck-threshold-seconds: 60
```

## Security

The dashboard is disabled by default and does not secure `/ghostwork/**` automatically.

Applications should explicitly protect or expose the dashboard path through Spring Security according to their environment. For production systems, prefer restricting it to internal networks or authenticated administrator users.

To disable the dashboard:

```yaml
ghostwork:
  dashboard:
    enabled: false
```

## License

Apache License, Version 2.0.
