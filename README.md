# SpeedrunnerVsHunter 1.0.0

A lightweight 1v1 Speedrunner vs Hunter plugin for Paper 1.21.11 (Java 21).

## Build
Install JDK 21 and Maven, then run from this directory:

```bash
mvn clean package
```

The plugin JAR will be `target/SpeedrunnerVsHunter-1.0.0.jar`.

## Install
1. Run a Paper 1.21.11 server at least once.
2. Stop the server.
3. Copy the JAR into the server's `plugins/` folder.
4. Start the server again.

## Play
An operator creates the match with `/svh create` (the creator's location becomes the initial spawn). Set a shared start point with `/svh setspawn` if needed. Both players run `/svh join`. An operator assigns `/svh runner <player>` and `/svh hunter <player>`, or `/svh random`, then `/svh start`.

Commands: `/svh help`, `/svh create`, `/svh join`, `/svh leave`, `/svh setspawn`, `/svh runner <player>`, `/svh hunter <player>`, `/svh random`, `/svh start`, `/svh stop`, `/svh info`.

Permission `svh.admin` defaults to operators.
