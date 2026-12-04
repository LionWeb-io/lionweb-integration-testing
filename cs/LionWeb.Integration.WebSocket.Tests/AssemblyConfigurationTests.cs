// Copyright 2024 TRUMPF Laser GmbH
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
// SPDX-FileCopyrightText: 2024 TRUMPF Laser GmbH
// SPDX-License-Identifier: Apache-2.0

#pragma warning disable CS1591 // Missing XML comment for publicly visible type or member

namespace LionWeb.Integration.WebSocket.Tests;

public class AssemblyConfigurationTests
{
    [Test]
    public void LionWebTsVersion()
    {
        var lionWebTsVersion = TsClientProcessesExtensions.LionWebTsVersion;
        Console.WriteLine($"LionWeb TS packages version: {lionWebTsVersion}");

        Assert.That(lionWebTsVersion, Is.Not.Null);
    }

    [Test]
    public void LionWebJvmVersion()
    {
        var lionWebJvmVersion = JvmClientProcessesExtensions.LionWebJvmVersion;
        Console.WriteLine($"LionWeb JVM artifacts version: {lionWebJvmVersion}");

        Assert.That(lionWebJvmVersion, Is.Not.Null);
    }

    [Test]
    public void Configuration()
    {
        var configuration = AssemblyConfigurationAttribute.Configuration;
        Console.WriteLine(configuration);

        Assert.That(configuration, Is.Not.Null);
    }
}