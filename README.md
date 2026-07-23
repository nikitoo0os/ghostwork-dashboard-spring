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
    <version>0.1.0</version>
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

## License

Apache License, Version 2.0.

