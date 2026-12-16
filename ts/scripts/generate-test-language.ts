#!/usr/bin/env -S node --no-warnings


// Copyright 2026 TRUMPF Laser SE and other contributors
//
// Licensed under the Apache License, Version 2.0 (the "License")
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
// SPDX-FileCopyrightText: 2026 TRUMPF Laser SE and other contributors
// SPDX-License-Identifier: Apache-2.0


import { DataType, Enumeration, LanguageFactory, Link, LionWebVersions, serializeLanguagesFor } from "@lionweb/core"
import type { StringsMapper } from "@lionweb/ts-utils"
import { writeJsonAsFileSync } from "@lionweb/node-utils"
import { generatePlantUmlForLanguage, languageAsText, migratedToLionWebVersion } from "@lionweb/utilities"
import { writeFileSync } from "node:fs"


// configure a convenient factory for producing a Language:
const keyAndIdMapper: StringsMapper = (...names: string[]) =>
    names.length === 1
        ? names[0]
        : names.slice(1).join("-")
const factory = new LanguageFactory("TestLanguage", "0", keyAndIdMapper, keyAndIdMapper)


// generate an enumeration with the given name, and literals named `literal1`, `literal2`, and `literal3`:
const generateTestEnumeration = (name: string): Enumeration => {
    const enumeration = factory.enumeration(name)
    enumeration.havingLiterals(...(
        [1, 2, 3].map((n) => factory.enumerationLiteral(enumeration, `literal${n}`))
    ))
    return enumeration
}
// generate two test enumerations:
const TestEnumeration = generateTestEnumeration("TestEnumeration")
generateTestEnumeration("SecondTestEnumeration")


const { builtinsFacade } = LionWebVersions.v2023_1
const { primitiveTypes: builtinPrimitives, classifiers: builtinClassifiers } = builtinsFacade

// generate a `DataTypeTestConcept` concept with boolean-, integer-, string-, and TestEnumeration-typed properties, both required and optional:
const { booleanDataType, integerDataType, stringDataType } = builtinPrimitives
const DataTypeTestConcept = factory.concept("DataTypeTestConcept", false)
const namedDataTypes: Record<string, DataType> = {
    "boolean": booleanDataType,
    "integer": integerDataType,
    "string": stringDataType,
    "enum": TestEnumeration
}
;[false, true].forEach((optional) => {
    Object.entries(namedDataTypes)
        .forEach(
            ([typeName, dataType]) => {
                const property = factory.property(DataTypeTestConcept, `${typeName}Value_${optional ? "0_" : ""}1`).ofType(dataType)
                if (optional) {
                    property.isOptional()
                }
        })
})


// generate a `LinkTestConcept` concept with containments and references in all cardinalities:
const LinkTestConcept = factory.concept("LinkTestConcept", false).implementing(builtinClassifiers.inamed)
type LinkType = "containment" | "reference"
const linkTypes: LinkType[] = ["containment", "reference"]
linkTypes.forEach((linkType) => {
    ;[false, true].forEach((multiple) => {
        ;[true, false].forEach((optional) => {
            const cardinalityString = (!optional && !multiple)
                ? "1"
                : `${optional ? "0" : "1"}_${multiple ? "n" : "1"}`
            const link = (factory[linkType](LinkTestConcept, `${linkType}_${cardinalityString}`) as Link).ofType(LinkTestConcept)
            if (optional) {
                link.isOptional()
            }
            if (multiple) {
                link.isMultiple()
            }
        })
    })
})
// add a second single-optional containment:
factory.containment(LinkTestConcept, "otherContainment_0_1").ofType(LinkTestConcept).isOptional()


// generate a test annotation:
const TestAnnotation = factory.annotation("TestAnnotation").annotating(builtinClassifiers.node).implementing(builtinClassifiers.inamed)
factory.reference(TestAnnotation, "ref").ofType(builtinClassifiers.node)
factory.containment(TestAnnotation, "containment").ofType(builtinClassifiers.node).isOptional()


// generate a restricted annotation that only annotates LinkTestConcept (not Node):
factory.annotation("RestrictedTestAnnotation").annotating(LinkTestConcept).implementing(builtinClassifiers.inamed)


// generate a test partition:
const TestPartition = factory.concept("TestPartition", false).implementing(builtinClassifiers.inamed).isPartition()
factory.containment(TestPartition, "links").ofType(LinkTestConcept).isOptional().isMultiple()
factory.containment(TestPartition, "data").ofType(DataTypeTestConcept).isOptional()


const testLanguage = factory.language
const languagesPath = "../testLanguage"
const writeJsonAsFileWith2SpacesSync = (path: string, json: unknown) => {
    writeJsonAsFileSync(path, json, 2)
}


// persist a textualization and a PlantUML graph of the language:
writeFileSync(`${languagesPath}/testLanguage.txt`, languageAsText(testLanguage))
writeFileSync(`${languagesPath}/testLanguage.puml`, generatePlantUmlForLanguage(testLanguage))


// serialize in 2023.1, 2024.1, and 2026.1 format (including migration where necessary):
const serializedTestLanguage = serializeLanguagesFor({ languages: [testLanguage], lionWebVersion: LionWebVersions.v2023_1 })
writeJsonAsFileWith2SpacesSync(`${languagesPath}/testLanguage.2023.1.json`, serializedTestLanguage)
writeJsonAsFileWith2SpacesSync(`${languagesPath}/testLanguage.2024.1.json`, migratedToLionWebVersion(serializedTestLanguage, LionWebVersions.v2024_1))
writeJsonAsFileWith2SpacesSync(`${languagesPath}/testLanguage.2026.1.json`, migratedToLionWebVersion(serializedTestLanguage, LionWebVersions.v2026_1))


console.log(`Generated artifacts for test language.`)

