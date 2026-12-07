# eCampus architecture

Diagrams are written in [Mermaid](https://mermaid.js.org/): GitHub renders them, and VS Code does with the
"Markdown Preview Mermaid Support" extension. Update them in the same commit as the code they describe.

## 1. Deployment (compose.yaml)

```mermaid
flowchart LR
    client([HTTP client])

    subgraph compose[docker compose]
        ecampus["ecampus-service<br/>Spring Boot :8080"]
        notif["notification-service<br/>Spring Boot :8081<br/>(scaffold, no endpoints yet)"]
        db[("PostgreSQL 17<br/>:5432")]
    end

    client -- "REST + JWT" --> ecampus
    ecampus -- "JPA / JDBC" --> db
    ecampus -. "not wired yet" .-> notif
```

Without the `postgres` profile, ecampus-service runs on an in-memory H2 database.

## 2. ecampus-service layers

```mermaid
flowchart TB
    subgraph security[Security]
        JwtFilter --> JwtService
        JwtService --> CustomUserDetailsService
        SecurityConfig
    end

    subgraph web[Controllers]
        AuthController
        ProgramController
        ModuleController
        ActivityController
        AssignmentController
    end

    subgraph services[Services]
        ProgramService
        ModuleService
        ActivityService
        AssignmentService
        RightsService["RightsService<br/>(not called yet)"]
        CurrentUserService["CurrentUserService<br/>(not called yet)"]
    end

    subgraph events[Lifecycle notifications: Observer]
        Scheduler["LearningObjectLifecycleScheduler<br/>@Scheduled, daily 07:00"]
        Notifier["EnrolledLearnersNotifier<br/>@Async @TransactionalEventListener"]
        NotificationService["NotificationService<br/>(LoggingNotificationService)"]
    end

    subgraph repos[Repositories: Spring Data JPA]
        UserRepository
        AdminRepository
        LearningObjectRepository
        ProgramRepository
        ModuleRepository
        ActivityRepository
        EnrollementRepository
    end

    JwtFilter --> web
    AuthController --> JwtService & UserRepository
    ProgramController --> ProgramService
    ModuleController --> ModuleService
    ActivityController --> ActivityService
    AssignmentController --> AssignmentService

    ProgramService --> ProgramRepository & ModuleRepository
    ModuleService --> ModuleRepository & ProgramRepository & ActivityRepository
    ActivityService --> ActivityRepository
    AssignmentService --> ProgramRepository & AdminRepository
    RightsService --> ProgramRepository & EnrollementRepository
    CurrentUserService --> UserRepository
    CustomUserDetailsService --> UserRepository

    ProgramService -- "RESCHEDULED event" --> Notifier
    Scheduler --> LearningObjectRepository
    Scheduler -- "STARTING / ENDING event" --> Notifier
    Notifier --> EnrollementRepository
    Notifier --> NotificationService
```

## 3. Domain model (Java classes)

```mermaid
classDiagram
    direction TB

    class User {
        <<abstract>>
        Long id
        String login
        String hashPassword
    }
    class Admin {
        int privilegeLevel  1..3
    }
    class Learner {
        String preferredLearningLanguage
    }
    User <|-- Admin
    User <|-- Learner

    class LearningObject {
        <<abstract>>
        Long id
        String title
        String description
        LocalDate startDate
        LocalDate endDate
        +getParent() LearningObject
        +duplicate()* LearningObject
        +isOpenOn(LocalDate) boolean
    }
    class Program
    class Module {
        int threeshold
    }
    class Activity {
        ActivityTypes type
        int points
        int duration
    }
    class ActivityTypes {
        <<enumeration>>
        READING
        VIDEO
        QUIZ
    }
    LearningObject <|-- Program
    LearningObject <|-- Module
    LearningObject <|-- Activity
    Activity --> ActivityTypes

    Program "0..1" o-- "*" Module : modules (cascade REMOVE)
    Module "0..1" o-- "*" Activity : activities (cascade PERSIST, MERGE, REMOVE)
    LearningObject "*" --> "0..1" Admin : createdBy
    LearningObject "*" --> "*" Admin : assignedAdmins

    class Enrollement {
        Long id
        LocalDateTime enrolledAt
    }
    Enrollement "*" --> "1" Learner : learner
    Enrollement "*" --> "1" LearningObject : learningObject
    Enrollement "*" --> "0..1" Admin : enrolledBy
```

## 4. Database schema (entity relationship)

Both hierarchies use `InheritanceType.JOINED`: each subclass has its own table whose `id` is both its primary key
and a foreign key to the parent table.

```mermaid
erDiagram
    users {
        bigint id PK
        varchar login
        varchar hash_password
    }
    admin {
        bigint id PK, FK
        int privilege_level
    }
    learner {
        bigint id PK, FK
        varchar preferred_learning_language
    }
    learning_object {
        bigint id PK
        varchar title
        varchar description
        date start_date
        date end_date
        bigint created_by_id FK "nullable"
    }
    program {
        bigint id PK, FK
    }
    module {
        bigint id PK, FK
        int threeshold
        bigint program_id FK "nullable: independent module"
    }
    activity {
        bigint id PK, FK
        varchar type "READING | VIDEO | QUIZ"
        int points
        int duration
        bigint module_id FK "nullable: independent activity"
    }
    learning_object_admin {
        bigint learning_object_id PK, FK
        bigint admin_id PK, FK
    }
    enrollement {
        bigint id PK
        bigint learner_id FK "not null"
        bigint learning_object_id FK "not null"
        bigint enrolled_by_id FK "nullable"
        timestamp enrolled_at
    }

    users ||--o| admin : "is a"
    users ||--o| learner : "is a"
    learning_object ||--o| program : "is a"
    learning_object ||--o| module : "is a"
    learning_object ||--o| activity : "is a"

    program |o--o{ module : contains
    module |o--o{ activity : contains

    admin |o--o{ learning_object : "created"
    learning_object ||--o{ learning_object_admin : ""
    admin ||--o{ learning_object_admin : "assigned to"

    learner ||--o{ enrollement : ""
    learning_object ||--o{ enrollement : ""
    admin |o--o{ enrollement : "enrolled by"
```

## 5. Lifecycle notification flow

```mermaid
sequenceDiagram
    autonumber
    participant S as LifecycleScheduler<br/>(cron 07:00)
    participant P as ProgramService
    participant E as ApplicationEventPublisher
    participant N as EnrolledLearnersNotifier<br/>(@Async)
    participant R as EnrollementRepository
    participant NS as NotificationService

    alt daily job
        S->>S: findByStartDate / findByEndDate(today + leadDays)
        S->>E: publish(STARTING / ENDING)
    else program dates changed
        P->>E: publish(RESCHEDULED)
        Note over E,N: delivered after the transaction commits
    end
    E-)N: onLifecycleEvent(event)
    N->>R: findSubscribedLearners(learningObjectId)
    loop each learner
        N->>NS: notify(learner, event)
    end
```
