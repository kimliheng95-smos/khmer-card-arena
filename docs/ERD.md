# Database (ERD)

Hibernate creates/updates the schema automatically (`spring.jpa.hibernate.ddl-auto=update`, PostgreSQL).

```mermaid
erDiagram
    USERS ||--o{ ROOMS : hosts
    USERS ||--o{ ROOM_PLAYERS : "sits as"
    ROOMS ||--o{ ROOM_PLAYERS : has

    USERS {
        bigint id PK
        varchar username UK
        varchar email UK
        varchar password_hash
        varchar display_name
        bigint chips "default 10000"
        bigint rounds_played
        bigint rounds_won
        bigint rounds_lost
        timestamp created_at
    }
    ROOMS {
        bigint id PK
        varchar room_code UK "6 chars"
        bigint host_id FK
        varchar room_type "PRIVATE | PUBLIC"
        varchar game_type "BACCARAT | POK_DENG | TIEN_LEN | DICE"
        int max_players "2..6"
        varchar status "WAITING | PLAYING | FINISHED"
        timestamp created_at
    }
    ROOM_PLAYERS {
        bigint id PK
        bigint room_id FK
        bigint user_id FK
        boolean is_host
        timestamp joined_at
        timestamp left_at "null while seated"
    }
```

Game state (shoe, seats, current bets, history) lives **in memory** per room while a game is
running; only the outcome of each round (chips and win/loss stats) is persisted on `USERS`.
After a server restart rooms that were `PLAYING` are reset to `WAITING`.
