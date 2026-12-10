# eCampus: learning project

This is a personal learning project. The developer is a **beginner in Java and Spring**; the goal is to get better at
Java, not only to ship features. Every change is also a lesson.

## Explain the concepts behind every change

When writing, changing or reviewing code, explain each concept the change relies on, in beginner terms:

- **Name the concept, then say what it is and why it is used here.** E.g. "`@Override`: marks a method that replaces
  the parent class's version; the compiler checks the signature really matches."
- **Prioritise core Java concepts**, since those transfer everywhere: classes and inheritance, abstract classes,
  interfaces, polymorphism and dynamic dispatch, access modifiers (`public`/`protected`/private), `static`,
  `final`, generics, records, `Optional`, collections (`List`, `ArrayList`, immutable `List.of`), lambdas and method
  references, streams, exceptions, `null` handling, `equals`/`hashCode`, object identity vs equality.
- **Then the framework layer**: Spring (beans, dependency injection, `@Service`/`@RestController`, `@Transactional`,
  Spring Security) and JPA/Hibernate (entity states, ids and `@GeneratedValue`, relationships, cascades, lazy
  loading, transactions).
- **Name the design pattern** when one is used (e.g. Prototype for `duplicate()`, Template Method, Repository) and say
  what problem it solves.
- **Show the "why not the alternative"** when it teaches something: e.g. why `protected` would not compile in a given
  call, or why a cascade breaks another use case.
- **Use small concrete examples** (a few lines of code or a step-by-step trace with real values) rather than abstract
  definitions.
- **Point out common beginner mistakes** related to the change (shallow vs deep copy, mutating shared lists,
  comparing objects with `==`, swallowing exceptions...).
- **Explain tests too**: what each test proves, what mocks are (Mockito) and what they cannot prove, unit vs
  integration tests.
- **Suggest a next step** when relevant: a small exercise, or the official doc page worth reading.

Keep explanations proportional: a short paragraph per concept, a "Concepts used" section at the end of a change
summary, and no re-explaining a concept already explained earlier in the same conversation unless asked.

## Project rules

- Java 21, Spring Boot. The local machine only has JDK 11: build and run tests through Docker, e.g.
  `docker run --rm -v "$PWD":/app -v "$HOME/.m2":/root/.m2 -w /app maven:3.9-eclipse-temurin-21 mvn -pl services/ecampus-service -am test`
  Testcontainers integration tests (e.g. `NotificationKafkaIntegrationTest`) also need
  `--network host -v /var/run/docker.sock:/var/run/docker.sock`; without it they are skipped.
- See also [.github/instructions/spring.instructions.md](.github/instructions/spring.instructions.md).
