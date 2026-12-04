# JVM CLI delta test client

A CLI client for the LionWeb delta protocol, implemented in Kotlin on top of [LionWeb JVM](https://github.com/LionWeb-io/lionweb-jvm).
It's the JVM counterpart of the [C# client](../../cs/LionWeb.Integration.WebSocket.Client) and of the [TypeScript client](../../ts/delta-test-tools), and it's used in the same way by the [C# integration tests](../../cs/README.md): as a “foreign” client that connects to the C# repository.

The client changes its model through the regular API of LionWeb JVM (using dynamic nodes, with the test language loaded from [`testLanguage/`](../../testLanguage)), and relies on the `DeltaClient` of LionWeb JVM to translate those changes into commands.


## Building

```shell
$ ./gradlew installDist [-PlionwebJvmVersion=<version>]
```

The `lionwebJvmVersion` property determines the version of the LionWeb JVM artifacts that's used.
It's looked up in the local Maven repository first, and then on Maven Central.
To test a version of LionWeb JVM that's not released yet, publish it to the local Maven repository first, by running the following in a checkout of `lionweb-jvm`:

```shell
$ ./gradlew :core:publishToMavenLocal :client:publishToMavenLocal :server:publishToMavenLocal
```

and then pass that version (e.g. `1.6.2-SNAPSHOT`, see `gradle.properties` in `lionweb-jvm`) as the value of the `lionwebJvmVersion` property — or, when running the C# tests, as the value of the `LW_JVM_VERSION` environment variable.


## Running

Run the following from the root of this repository:

```shell
$ jvm/delta-test-client/build/install/delta-test-client/bin/delta-test-client <port> <clientID> [tasks]
```

The arguments are as follows:

- `<port>`: the port of the WebSocket where the LionWeb delta protocol repository is running on `localhost`.
- `<clientID>`: the ID that the client identifies itself with at the repository.
- `[tasks]`: a comma-separated list of tasks — the same ones as the [C# client](../../cs/LionWeb.Integration.WebSocket.Client/Tasks.cs) executes.

The options are as follows:

- `--lionweb-version=<version>`: the LionWeb version to use (default: `2023.1`).
- `--test-language=<path>`: the path of the serialization of the test language (default: `testLanguage/testLanguage.<version>.json`, relative to the working directory).
