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
import io.lionweb.client.delta.DeltaChannel
import io.lionweb.client.delta.DeltaClient
import io.lionweb.client.delta.DeltaEventReceiver
import io.lionweb.client.delta.messages.events.ErrorEvent
import io.lionweb.client.delta.messages.events.partitions.PartitionAdded
import io.lionweb.language.Annotation
import io.lionweb.language.Concept
import io.lionweb.language.Language
import io.lionweb.model.AnnotationInstance
import io.lionweb.model.ClassifierInstance
import io.lionweb.model.ClassifierInstanceUtils
import io.lionweb.model.Node
import io.lionweb.model.ReferenceValue
import io.lionweb.model.impl.DynamicAnnotationInstance
import io.lionweb.model.impl.DynamicNode
import io.lionweb.serialization.SerializationProvider
import io.lionweb.serialization.data.SerializationChunk
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/**
 * The tasks that the CLI client can execute.
 *
 * **DEV note**: these must be kept aligned with the `Tasks` enum in
 * `cs/LionWeb.Integration.WebSocket.Client/Tasks.cs`, which also documents each of the tasks.
 */
@Suppress("EnumEntryName")
enum class Task {
    SignOn,
    SubscribeToChangingPartitions,
    SignOff,
    Wait,
    AddPartition,
    AddStringValue_0_1,
    SetStringValue_0_1,
    DeleteStringValue_0_1,
    AddName_Containment_0_1,
    AddAnnotation,
    AddAnnotations,
    AddAnnotation_to_Containment_0_1,
    AddAnnotationWithLanguageReference,
    DeleteAnnotation,
    MoveAnnotationInSameParent,
    MoveAnnotationFromOtherParent,
    MoveAndReplaceAnnotationInSameParent,
    MoveAndReplaceAnnotationFromOtherParent,
    AddReference_0_1_to_Containment_0_1,
    AddReference_0_1_to_Containment_1,
    DeleteReference_0_1,
    AddContainment_0_1,
    AddContainment_1,
    ReplaceContainment_0_1,
    DeleteContainment_0_1,
    AddContainment_0_1_Containment_0_1,
    AddContainment_1_Containment_0_1,
    AddContainment_0_n,
    AddContainment_0_n_Containment_0_n,
    AddContainment_1_n,
    MoveChildInSameContainmentInSameParent_Forward,
    MoveChildInSameContainmentInSameParent_Backward,
    MoveChildFromOtherContainmentInSameParent_Single,
    MoveChildFromOtherContainmentInSameParent_Multiple,
    MoveChildFromContainmentInOtherParent_Single,
    MoveChildFromContainmentInOtherParent_Multiple,
    MoveAndReplaceChildInSameContainmentInSameParent_Forward,
    MoveAndReplaceChildInSameContainmentInSameParent_Backward,
    MoveAndReplaceChildFromOtherContainmentInSameParent_Single,
    MoveAndReplaceChildFromOtherContainmentInSameParent_Multiple,
    MoveAndReplaceChildFromContainmentInOtherParent_Single,
    MoveAndReplaceChildFromContainmentInOtherParent_Multiple,
}

/**
 * A [DeltaClient] that hands over the partitions added by any client,
 * and that reports the errors it receives on stderr.
 */
private class TestDeltaClient(
    lionWebVersion: LionWebVersion,
    channel: DeltaChannel,
    clientId: String,
    private val partitionAdded: (SerializationChunk) -> Unit,
) : DeltaClient(lionWebVersion, channel, clientId, REPOSITORY_ID) {
    override fun onPartitionAdded(event: PartitionAdded) {
        partitionAdded(event.newPartition)
    }

    override fun onErrorEvent(event: ErrorEvent) {
        System.err.println("Error: received $event")
        super.onErrorEvent(event)
    }
}

/**
 * Executes [Task]s, by changing the model through the regular API of LionWeb JVM:
 * the [DeltaClient] is responsible for translating those changes into commands.
 */
class TaskExecutor(
    private val lionWebVersion: LionWebVersion,
    private val testLanguage: Language,
    channel: DeltaChannel,
    private val clientId: String,
) {
    private val client = TestDeltaClient(lionWebVersion, channel, clientId, ::adoptPartition)
    private val receivedEvents = AtomicInteger(0)
    private var expectedEvents = 0

    /** The partitions known to this client, in the order in which they became known. */
    private val partitions = CopyOnWriteArrayList<Node>()

    private val serialization =
        SerializationProvider.getStandardJsonSerialization(lionWebVersion).apply {
            registerLanguage(testLanguage)
            enableDynamicNodes()
        }

    init {
        client.registerLanguage(testLanguage)
        // (registered after the client itself, so events are counted after they've been applied)
        channel.registerEventReceiver(
            DeltaEventReceiver { event ->
                println("client \"$clientId\" received event: $event")
                receivedEvents.incrementAndGet()
            },
        )
    }

    private val testPartition = testLanguage.getConceptByName("TestPartition")!!
    private val dataTypeTestConcept = testLanguage.getConceptByName("DataTypeTestConcept")!!
    private val linkTestConcept = testLanguage.getConceptByName("LinkTestConcept")!!
    private val testAnnotation = testLanguage.getAnnotationByName("TestAnnotation")!!

    // model access:

    private fun node(
        concept: Concept,
        id: String,
    ) = DynamicNode(id, concept)

    private fun link(id: String) = node(linkTestConcept, id)

    private fun annotation(id: String) = DynamicAnnotationInstance(id, testAnnotation)

    private fun ClassifierInstance<*>.containment(name: String) = classifier.requireContainmentByName(name)

    private fun ClassifierInstance<*>.children(name: String): List<Node> = getChildren(containment(name))

    private fun ClassifierInstance<*>.child(name: String): Node =
        children(name).singleOrNull()
            ?: throw IllegalStateException("node $id has ${children(name).size} children in $name — expected exactly 1")

    private fun partition(): Node =
        partitions.firstOrNull() ?: throw IllegalStateException("client \"$clientId\" doesn't know any partition")

    /** ~ `partition.Data` in C# */
    private fun data() = partition().child("data")

    /** ~ `partition.Links[0]` in C# */
    private fun theLink() = partition().children("links")[0]

    /**
     * Starts tracking a partition that was added to the repository, unless it's one that this client added itself.
     * This client is subscribed to it already — provided that it executed the `SubscribeToChangingPartitions` task.
     */
    private fun adoptPartition(chunk: SerializationChunk) {
        // (the chunks in delta messages don't state the serialization format version)
        chunk.serializationFormatVersion = lionWebVersion.versionString
        val root =
            serialization
                .deserializeSerializationChunk(chunk)
                .filterIsInstance<Node>()
                .single { it.parent == null }
        if (partitions.none { it.id == root.id }) {
            partitions.add(root)
            client.monitorPartition(root, false)
        }
    }

    // model changes:

    /** Moves the given child to the given containment of the given parent, at the given index (default: at the end). */
    private fun move(
        child: Node,
        newParent: ClassifierInstance<*>,
        containmentName: String,
        index: Int? = null,
    ) {
        child.parent!!.removeChild(child)
        val containment = newParent.containment(containmentName)
        if (index == null) {
            newParent.addChild(containment, child)
        } else {
            newParent.addChild(containment, child, index)
        }
    }

    /** Puts the given replacement – which is part of the model already – in the place of the given child. */
    private fun moveAndReplace(
        replaced: Node,
        replacement: Node,
    ) {
        replacement.parent!!.removeChild(replacement)
        replace(replaced, replacement)
    }

    /** Puts the given replacement – which is not part of the model yet – in the place of the given child. */
    private fun replace(
        replaced: Node,
        replacement: Node,
    ) {
        val parent = replaced.parent!!
        val containment = replaced.containmentFeature!!
        val index = parent.getChildren(containment).indexOf(replaced)
        parent.removeChild(replaced)
        parent.addChild(containment, replacement, index)
    }

    private fun moveAnnotation(
        annotation: AnnotationInstance,
        newParent: ClassifierInstance<*>,
        index: Int? = null,
    ) {
        annotation.parent!!.removeAnnotation(annotation)
        if (index == null) {
            newParent.addAnnotation(annotation)
        } else {
            newParent.addAnnotation(index, annotation)
        }
    }

    private fun moveAndReplaceAnnotation(
        replaced: AnnotationInstance,
        replacement: AnnotationInstance,
    ) {
        replacement.parent!!.removeAnnotation(replacement)
        val parent = replaced.parent!!
        val index = parent.annotations.indexOf(replaced)
        parent.removeAnnotation(replaced)
        parent.addAnnotation(index, replacement)
    }

    private fun setReference(
        node: Node,
        referenceName: String,
        target: Node?,
    ) {
        val reference = node.classifier.requireReferenceByName(referenceName)
        node.setReferenceValues(reference, if (target == null) emptyList() else listOf(ReferenceValue(target, null)))
    }

    // waiting:

    private fun waitForReceived(numberOfEvents: Int) {
        expectedEvents += numberOfEvents
        while (receivedEvents.get() < expectedEvents) {
            Thread.sleep(10)
        }
        println("(client \"$clientId\" received a total of ${receivedEvents.get()} events so far)")
    }

    fun execute(task: Task) {
        when (task) {
            // queries:

            Task.SignOn -> client.sendSignOnRequest()

            Task.SubscribeToChangingPartitions -> client.sendSubscribeToChangingPartitionsRequest(true, true)

            Task.SignOff -> client.sendSignOffRequest()

            Task.Wait -> waitForReceived(1)

            // partitions:

            Task.AddPartition -> {
                val partition = node(testPartition, "partition")
                ClassifierInstanceUtils.setPropertyValueByName(partition, "name", "my test partition")
                partition.addChild(partition.containment("data"), node(dataTypeTestConcept, "data"))
                partition.addChild(partition.containment("links"), link("link"))
                partitions.add(partition)
                client.addPartition(partition)
                waitForReceived(1)
            }

            // properties:

            Task.AddStringValue_0_1 -> {
                ClassifierInstanceUtils.setPropertyValueByName(data(), "stringValue_0_1", "new property")
                waitForReceived(1)
            }

            Task.SetStringValue_0_1 -> {
                ClassifierInstanceUtils.setPropertyValueByName(data(), "stringValue_0_1", "changed property")
                waitForReceived(1)
            }

            Task.DeleteStringValue_0_1 -> {
                ClassifierInstanceUtils.setPropertyValueByName(data(), "stringValue_0_1", null)
                waitForReceived(1)
            }

            Task.AddName_Containment_0_1 -> {
                ClassifierInstanceUtils.setPropertyValueByName(theLink().child("containment_0_1"), "name", "my name")
                waitForReceived(1)
            }

            // annotations:

            Task.AddAnnotation -> {
                partition().addAnnotation(annotation("annotation"))
                waitForReceived(1)
            }

            Task.AddAnnotations -> {
                partition().addAnnotation(annotation("annotation0"))
                partition().addAnnotation(annotation("annotation1"))
                waitForReceived(2)
            }

            Task.AddAnnotation_to_Containment_0_1 -> {
                theLink().child("containment_0_1").addAnnotation(annotation("annotation"))
                waitForReceived(1)
            }

            Task.AddAnnotationWithLanguageReference -> {
                val annotation = annotation("annotation")
                annotation.setReferenceValues(
                    testAnnotation.requireReferenceByName("ref"),
                    listOf(ReferenceValue(dataTypeTestConcept.requirePropertyByName("booleanValue_0_1"), null)),
                )
                partition().addAnnotation(annotation)
                waitForReceived(1)
            }

            Task.DeleteAnnotation -> {
                val annotations = partition().annotations.toList()
                annotations.forEach { partition().removeAnnotation(it) }
                waitForReceived(annotations.size)
            }

            Task.MoveAnnotationInSameParent -> {
                moveAnnotation(partition().annotations.last(), partition(), 0)
                waitForReceived(1)
            }

            Task.MoveAnnotationFromOtherParent -> {
                val annotations = theLink().child("containment_0_1").annotations.toList()
                annotations.forEach { moveAnnotation(it, partition()) }
                waitForReceived(annotations.size)
            }

            Task.MoveAndReplaceAnnotationInSameParent -> {
                moveAndReplaceAnnotation(partition().annotations.first(), partition().annotations.last())
                waitForReceived(1)
            }

            Task.MoveAndReplaceAnnotationFromOtherParent -> {
                moveAndReplaceAnnotation(
                    partition().annotations.first(),
                    theLink().child("containment_0_1").annotations.first(),
                )
                waitForReceived(1)
            }

            // references:

            Task.AddReference_0_1_to_Containment_0_1 -> {
                setReference(theLink(), "reference_0_1", theLink().child("containment_0_1"))
                waitForReceived(1)
            }

            Task.AddReference_0_1_to_Containment_1 -> {
                setReference(theLink(), "reference_0_1", theLink().child("containment_1"))
                waitForReceived(1)
            }

            Task.DeleteReference_0_1 -> {
                setReference(theLink(), "reference_0_1", null)
                waitForReceived(1)
            }

            // containments:

            Task.AddContainment_0_1 -> {
                theLink().addChild(theLink().containment("containment_0_1"), link("containment_0_1"))
                waitForReceived(1)
            }

            Task.AddContainment_1 -> {
                theLink().addChild(theLink().containment("containment_1"), link("containment_1"))
                waitForReceived(1)
            }

            Task.ReplaceContainment_0_1 -> {
                replace(theLink().child("containment_0_1"), link("substitute"))
                waitForReceived(1)
            }

            Task.DeleteContainment_0_1 -> {
                theLink().removeChild(theLink().child("containment_0_1"))
                waitForReceived(1)
            }

            Task.AddContainment_0_1_Containment_0_1 -> {
                val parent = theLink().child("containment_0_1")
                parent.addChild(parent.containment("containment_0_1"), link("containment_0_1_containment_0_1"))
                waitForReceived(1)
            }

            Task.AddContainment_1_Containment_0_1 -> {
                val parent = theLink().child("containment_1")
                parent.addChild(parent.containment("containment_0_1"), link("containment_1_containment_0_1"))
                waitForReceived(1)
            }

            Task.AddContainment_0_n -> {
                theLink().addChild(theLink().containment("containment_0_n"), link("containment_0_n_child0"))
                theLink().addChild(theLink().containment("containment_0_n"), link("containment_0_n_child1"))
                waitForReceived(2)
            }

            Task.AddContainment_0_n_Containment_0_n -> {
                val outerChild = link("containment_0_n_child0_deep")
                outerChild.addChild(
                    outerChild.containment("containment_0_n"),
                    link("containment_0_n_containment_0_n_child0"),
                )
                theLink().addChild(theLink().containment("containment_0_n"), outerChild)
                waitForReceived(1)
            }

            Task.AddContainment_1_n -> {
                theLink().addChild(theLink().containment("containment_1_n"), link("containment_1_n_child0"))
                theLink().addChild(theLink().containment("containment_1_n"), link("containment_1_n_child1"))
                waitForReceived(2)
            }

            // containments — move:

            Task.MoveChildInSameContainmentInSameParent_Forward -> {
                val children = theLink().children("containment_0_n")
                move(children.first(), theLink(), "containment_0_n", children.size - 1)
                waitForReceived(1)
            }

            Task.MoveChildInSameContainmentInSameParent_Backward -> {
                move(theLink().children("containment_0_n").last(), theLink(), "containment_0_n", 0)
                waitForReceived(1)
            }

            Task.MoveChildFromOtherContainmentInSameParent_Single -> {
                move(theLink().child("containment_0_1"), theLink(), "containment_1")
                waitForReceived(1)
            }

            Task.MoveChildFromOtherContainmentInSameParent_Multiple -> {
                move(theLink().children("containment_0_n").last(), theLink(), "containment_1_n", 1)
                waitForReceived(1)
            }

            Task.MoveChildFromContainmentInOtherParent_Single -> {
                move(theLink().child("containment_0_1").child("containment_0_1"), theLink(), "containment_1")
                waitForReceived(1)
            }

            Task.MoveChildFromContainmentInOtherParent_Multiple -> {
                move(
                    theLink().children("containment_0_n").last().children("containment_0_n").first(),
                    theLink(),
                    "containment_1_n",
                    1,
                )
                waitForReceived(1)
            }

            // containments — move and replace:

            Task.MoveAndReplaceChildInSameContainmentInSameParent_Forward -> {
                val children = theLink().children("containment_0_n")
                moveAndReplace(children.last(), children.first())
                waitForReceived(1)
            }

            Task.MoveAndReplaceChildInSameContainmentInSameParent_Backward -> {
                val children = theLink().children("containment_0_n")
                moveAndReplace(children.first(), children.last())
                waitForReceived(1)
            }

            Task.MoveAndReplaceChildFromOtherContainmentInSameParent_Single -> {
                moveAndReplace(theLink().child("containment_1"), theLink().child("containment_0_1"))
                waitForReceived(1)
            }

            Task.MoveAndReplaceChildFromOtherContainmentInSameParent_Multiple -> {
                moveAndReplace(
                    theLink().children("containment_1_n")[1],
                    theLink().children("containment_0_n").last(),
                )
                waitForReceived(1)
            }

            Task.MoveAndReplaceChildFromContainmentInOtherParent_Single -> {
                moveAndReplace(
                    theLink().child("containment_1").child("containment_0_1"),
                    theLink().child("containment_0_1").child("containment_0_1"),
                )
                waitForReceived(1)
            }

            Task.MoveAndReplaceChildFromContainmentInOtherParent_Multiple -> {
                moveAndReplace(
                    theLink().children("containment_1_n").last(),
                    theLink().children("containment_0_n").last().children("containment_0_n").last(),
                )
                waitForReceived(1)
            }
        }
    }
}
