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

#pragma warning disable CS1591 // Missing XML comment for publicly visible type or member

using System.Diagnostics;
using System.Runtime.InteropServices;

namespace LionWeb.Integration.WebSocket.Tests;

public static class JvmClientProcessesExtensions
{
    private const string ProjectDir = "jvm/delta-test-client";

    private static bool IsWindows => RuntimeInformation.IsOSPlatform(OSPlatform.Windows);

    public static Process JvmClient(string clientId, int port, IEnumerable<string> tasks,
        out string readyTrigger,
        out string errorTrigger)
    {
        var process = LocalProcess(
            $"{ProjectDir}/build/install/delta-test-client/bin/delta-test-client{(IsWindows ? ".bat" : "")}",
            $"{port}", clientId, string.Join(",", tasks)
        );

        process.StartInfo.UseShellExecute = false;
        readyTrigger = "LionWeb JVM delta protocol client";
        errorTrigger = "Exception";
        return process;
    }

    private static string RepoRoot =>
        Path.GetFullPath($"{Directory.GetCurrentDirectory()}/../../../../..");
    // cwd is assumed to be: <LionWeb dir.>/lionweb-integration-testing/cs/LionWeb.Integration.WebSocket.Tests/bin/Debug/net8.0
    // (hence 5x ../, leading to the repo’s root)

    private static Process LocalProcess(string executable, params string[] arguments)
    {
        var process = new Process();
        process.StartInfo.FileName = Path.Combine(RepoRoot, executable);
        process.StartInfo.WorkingDirectory = RepoRoot;
        process.StartInfo.Arguments = string.Join(" ", arguments);
        return process;
    }

    internal static string LionWebJvmVersion => AssemblyConfigurationAttribute.Get("LionWebJvmVersion");

    /// Builds the JVM client against the LionWeb JVM artifacts with version <see cref="LionWebJvmVersion"/>.
    internal static Process BuildJvmClient()
    {
        var process = LocalProcess(
            $"{ProjectDir}/gradlew{(IsWindows ? ".bat" : "")}",
            "--console=plain", "installDist", $"-PlionwebJvmVersion={LionWebJvmVersion}"
        );
        process.StartInfo.WorkingDirectory = Path.Combine(RepoRoot, ProjectDir);
        return process;
    }
}
