package com.example.data

/** One building's training (part 130): every troop building trains on its own. */
data class TrainQueue(val troop: TroopType, val qty: Long, val tier: Int, val endsAtMs: Long)

/** This troop type's queue, if it's training (finished or not). */
fun PlayerEmpire.trainQueue(t: TroopType): TrainQueue? = trainQueues.firstOrNull { it.troop == t }

/** What [b] is training right now, if anything. */
fun PlayerEmpire.trainingIn(b: BuildingType, nowMs: Long): TrainQueue? =
    trainQueues.firstOrNull { it.troop.building == b && it.endsAtMs > nowMs }

/** Queues still running, soonest first. */
fun PlayerEmpire.liveTrainQueues(nowMs: Long): List<TrainQueue> = trainQueues.filter { it.endsAtMs > nowMs }
