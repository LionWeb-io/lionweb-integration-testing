// Copyright 2026 LionWeb Project
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.
//
// SPDX-FileCopyrightText: 2026 LionWeb Project
// SPDX-License-Identifier: Apache-2.0

package io.lionweb.integration.delta

import io.lionweb.LionWebVersion
import io.lionweb.serialization.SerializationProvider
import io.lionweb.server.delta.WebSocketDeltaChannel
import java.io.File
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

const val REPOSITORY_ID = "myRepo"

private const val LIONWEB_VERSION_OPTION = "--lionweb-version="
private const val TEST_LANGUAGE_OPTION = "--test-language="

/**
 * A CLI app that implements a LionWeb delta protocol client on top of LionWeb JVM.
 *
 * `<port> <clientID> [tasks] [--lionweb-version=<version>] [--test-language=<path>]`
 *
 * It mirrors the CLI clients implemented in C# (`cs/LionWeb.Integration.WebSocket.Client`) and
 * TypeScript (`ts/delta-test-tools`).
 */
fun main(args: Array<String>) {
    val lionWebVersion =
        LionWebVersion.fromValue(
            args.firstOrNull { it.startsWith(LIONWEB_VERSION_OPTION) }?.removePrefix(LIONWEB_VERSION_OPTION) ?: "2023.1",
        )
    val testLanguagePath =
        args.firstOrNull { it.startsWith(TEST_LANGUAGE_OPTION) }?.removePrefix(TEST_LANGUAGE_OPTION)
            ?: "testLanguage/testLanguage.${lionWebVersion.versionString}.json"
    val trueArguments = args.filterNot { it.startsWith("--") }

    if (trueArguments.size < 2) {
        println(
            """
            A JVM-based app that implements a LionWeb delta protocol client.

            Parameters:
              - <port>: the port of the WebSocket where the LionWeb delta protocol repository is running on localhost
              - <clientID>: the ID that the client identifies itself with at the repository
              - [tasks]: a comma-separated list of tasks — one of ${Task.entries.joinToString(", ")}
              - $LIONWEB_VERSION_OPTION<version>: the LionWeb version to use (default: 2023.1)
              - $TEST_LANGUAGE_OPTION<path>: the path of the serialization of the test language
                (default: testLanguage/testLanguage.<version>.json, relative to the working directory)

                ASSUMPTION: the initial (states of the models) on client(s) and repository are identical!
            """.trimIndent(),
        )
        exitProcess(2)
    }

    val port = trueArguments[0].toInt()
    val clientId = trueArguments[1]
    val taskNames = trueArguments.getOrNull(2)?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
    val unrecognizedTasks = taskNames.filter { name -> Task.entries.none { it.name == name } }
    if (unrecognizedTasks.isNotEmpty()) {
        System.err.println("Error: unrecognized tasks encountered: ${unrecognizedTasks.joinToString(", ")}")
        exitProcess(2)
    }
    val tasks = taskNames.map { Task.valueOf(it) }

    val testLanguageFile = File(testLanguagePath)
    if (!testLanguageFile.isFile) {
        System.err.println("Error: test language not found at ${testLanguageFile.absolutePath}")
        exitProcess(2)
    }
    val testLanguage =
        SerializationProvider.getStandardJsonSerialization(lionWebVersion).loadLanguage(testLanguageFile)

    val (channel, url) = connect(port)
    val executor = TaskExecutor(lionWebVersion, testLanguage, channel, clientId)

    println("LionWeb JVM delta protocol client (with ID=$clientId) connected to repository on $url")
    println("\ttasks provided: ${if (tasks.isEmpty()) "none" else tasks.joinToString(", ")}")

    try {
        for (task in tasks) {
            println("client \"$clientId\" is executing task \"$task\"")
            executor.execute(task)
        }
    } catch (e: Throwable) {
        // (stack traces contain "Exception", which the test harness uses as error trigger)
        e.printStackTrace()
        System.err.println("Exception while executing tasks: $e")
    }
    println("client \"$clientId\" executed all tasks")

    // keep the process alive until it's killed by the test harness
    Thread.currentThread().join()
}

private const val CONNECTION_TIMEOUT_MS = 30_000L

/**
 * Connects to the repository running on localhost, returning the channel and the URL connected to.
 *
 * "localhost" can resolve to several addresses (IPv4 and IPv6), and the repository isn't necessarily
 * listening on the one that the JVM prefers (e.g. the C# one listens only on `::1` on macOS),
 * so all of them are tried — without changing the URL, as some repositories check the `Host` header.
 * The attempts are repeated for a while, as the repository might not be accepting connections yet
 * when this client is started.
 */
private fun connect(port: Int): Pair<WebSocketDeltaChannel, String> {
    val url = "ws://localhost:$port"
    val addresses = InetAddress.getAllByName("localhost")
    val deadline = System.currentTimeMillis() + CONNECTION_TIMEOUT_MS
    while (true) {
        for (address in addresses) {
            val channel = WebSocketDeltaChannel(URI(url))
            channel.setDnsResolver { address }
            if (channel.connectBlocking(5, TimeUnit.SECONDS)) {
                return Pair(channel, url)
            }
        }
        if (System.currentTimeMillis() > deadline) {
            System.err.println("Error: could not connect to $url (tried ${addresses.joinToString(", ")})")
            exitProcess(1)
        }
        Thread.sleep(200)
    }
}
