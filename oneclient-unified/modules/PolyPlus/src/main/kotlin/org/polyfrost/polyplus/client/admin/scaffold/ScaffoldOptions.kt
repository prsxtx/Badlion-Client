/* Scaffold options adapted from LiquidBounce 0.43.0, CCBlueX.
 * SPDX-License-Identifier: GPL-3.0-or-later */
package org.polyfrost.polyplus.client.admin.scaffold

import org.polyfrost.polyplus.client.admin.aiming.PrivateRotationOptions

/** Schema is shared by validation and the settings form, including all original ranges. */
data class ScaffoldField(val group:String,val property:String,val label:String,val kind:String,
    val low:Double=0.0,val high:Double=0.0,val choices:List<String> = emptyList())

class ScaffoldSettings {
    var delayMin=0;var delayMax=0;var minDist=0f;var timer=1f
    var technique="Normal";var sameY="Off";var tower="None"
    var expandLength=4;var normalRotation="Stabilized";var requiresSight=false
    var godModes=listOf("Jump");var forceSneakBelowCount=3;var godSneakMin=1;var godSneakMax=1
    var breezilyEdgeMin=.45f;var breezilyEdgeMax=.5f
    var towerMotion=.42f;var towerTrigger=.78f;var towerSlow=1f
    var pulldownTrigger=.1f;var karhuTimer=5f;var karhuTrigger=.06f;var karhuPulldown=true
    var safeWalk="Safe";var edgeMode="Stop";var edgeMin=.1f;var edgeMax=.15f
    var edgeKeepMin=1;var edgeKeepMax=2;var edgeSneakMin=0;var edgeSneakMax=0;var edgeJump=false
    var considerInventory=false;var rotationTiming="Normal";var swing="DoNotHide"
    var rotations=PrivateRotationOptions()
    var disallowed="minecraft:tnt,minecraft:cobweb,minecraft:nether_portal"
    var unfavorable="minecraft:crafting_table,minecraft:jigsaw,minecraft:smithing_table,minecraft:fletching_table,minecraft:enchanting_table,minecraft:cauldron,minecraft:magma_block"
    var autoBlock=true;var alwaysHold=false;var slotResetDelay=5;var doNotUseBelowCount=1
    var prediction=true;var bootstrapBackoff=.2f;var predictionCutoffDistance=.05f;var warmupPlacements=2
    var simulateAttempts=false;var failedAttemptsOnly=true;var clickTechnique="Human";var cpsMin=11;var cpsMax=14;var maxPerTick=2
    var autoSpeed=false;var ledge=true
    var sprintControl=false;var clientSprint="DoNotChange";var serverSprint="DoNotChange"
    var acceleration=false;var speedMultiplier=.6f;var accelerationGround=false
    var strafe=false;var strafeSpeed=.247f;var strafeHypixel=false;var strafeGround=false
    var strafeOnJump=false;var straightSpeedMin=.48f;var straightSpeedMax=.49f;var diagonalSpeedMin=.48f;var diagonalSpeedMax=.49f
    var speedLimiter=false;var speedLimit=.11f
    var blink=false;var blinkTimeMin=50;var blinkTimeMax=250;var blinkFlushOn=emptyList<String>()
    var eagle=false;var eagleBlocksMin=0;var eagleBlocksMax=0;var eagleEdgeMin=.01f;var eagleEdgeMax=.05f;var eagleGround=true
    var down=false;var telly=false;var tellyReset="Reset";var straightTicks=0;var jumpMin=0;var jumpMax=0;var aimOnTower=true
    var stabilizeMovement=true;var ceiling=false;var headHitter=false;var headJumpMin=0;var headJumpMax=0
    var render=true;var clump=true;var startSize=1f;var endSize=.8f;var startCurve="Linear";var endCurve="Linear"
    var fadeInCurve="Linear";var fadeOutCurve="Linear";var inTime=500;var outTime=500
    var color="#5A00FF00";var outlineColor="#FF00FF00"
    fun validate() {
        ScaffoldFields.validate(this)
        rotations.validate();require(rotations.mode in listOf("Linear","Sigmoid","Acceleration"))
        require(delayMax>=delayMin&&godSneakMax>=godSneakMin&&breezilyEdgeMax>=breezilyEdgeMin)
        require(edgeMax>=edgeMin&&edgeKeepMax>=edgeKeepMin&&edgeSneakMax>=edgeSneakMin)
        require(cpsMax>=cpsMin&&straightSpeedMax>=straightSpeedMin&&diagonalSpeedMax>=diagonalSpeedMin)
        require(blinkTimeMax>=blinkTimeMin&&eagleBlocksMax>=eagleBlocksMin&&eagleEdgeMax>=eagleEdgeMin)
        require(jumpMax>=jumpMin&&headJumpMax>=headJumpMin)
        for(ids in listOf(disallowed,unfavorable))require(ids.length<=8192&&ids.split(',').all {it.trim().matches(Regex("[a-z0-9_.-]+:[a-z0-9_./-]+"))})
        require(color.matches(Regex("#[0-9a-fA-F]{8}"))&&outlineColor.matches(Regex("#[0-9a-fA-F]{8}")))
    }
}

object ScaffoldFields {
    private val sprint=listOf("DoNotChange","ForceSprint","ForceNoSprint","NoSprintOnPlace","NoSprintOnGround")
    val curves=listOf("Linear","QuadIn","QuadOut","QuadInOut","ExponentialIn","ExponentialOut","None")
    val fields=buildList {
        fun n(g:String,p:String,l:String,a:Double,b:Double)=add(ScaffoldField(g,p,l,"number",a,b))
        fun b(g:String,p:String,l:String)=add(ScaffoldField(g,p,l,"toggle"))
        fun c(g:String,p:String,l:String,vararg v:String)=add(ScaffoldField(g,p,l,"choice",choices=v.toList()))
        fun m(g:String,p:String,l:String,vararg v:String)=add(ScaffoldField(g,p,l,"multi",choices=v.toList()))
        fun t(g:String,p:String,l:String)=add(ScaffoldField(g,p,l,"text"))
        n("General","delayMin","Delay min (ticks)",0.0,40.0);n("General","delayMax","Delay max (ticks)",0.0,40.0)
        n("General","minDist","MinDist",0.0,.25);n("General","timer","Timer",.01,10.0)
        c("General","technique","Technique","Normal","Expand","GodBridge","Breezily")
        c("General","sameY","SameY","Off","On","JumpKey","Falling","Hypixel")
        c("General","tower","Tower","None","Motion","Pulldown","Karhu-2024-05-10","Vulcan-2.8.8","Hypixel-2026-07-12")
        b("General","autoSpeed","AutoSpeed");b("General","ledge","Ledge")
        c("General","swing","Swing","DoNotHide","HideForClient")
        c("Normal","normalRotation","RotationMode","Stabilized","Center","Random","NearestRotation","ReverseYaw","DiagonalYaw","AngleYaw","EdgePoint")
        b("Normal","requiresSight","RequiresSight");b("Normal","down","Down");b("Normal","stabilizeMovement","StabilizeMovement")
        b("Normal","ceiling","Ceiling");b("Normal","headHitter","HeadHitter")
        n("Normal","headJumpMin","HeadHitter JumpDelay min",0.0,20.0);n("Normal","headJumpMax","HeadHitter JumpDelay max",0.0,20.0)
        n("Expand","expandLength","Length",1.0,10.0)
        m("GodBridge","godModes","Modes","Jump","Sneak","StopInput","Backwards")
        n("GodBridge","forceSneakBelowCount","ForceSneakBelowCount",0.0,10.0)
        n("GodBridge","godSneakMin","SneakTime min",1.0,10.0);n("GodBridge","godSneakMax","SneakTime max",1.0,10.0)
        n("Breezily","breezilyEdgeMin","EdgeDistance min",.25,.5);n("Breezily","breezilyEdgeMax","EdgeDistance max",.25,.5)
        n("Tower","towerMotion","Motion",0.0,1.0);n("Tower","towerTrigger","TriggerHeight",.76,1.0);n("Tower","towerSlow","Slow",0.0,3.0)
        n("Tower","pulldownTrigger","Pulldown Trigger",0.0,.2);n("Tower","karhuTimer","Karhu Timer",.1,10.0)
        n("Tower","karhuTrigger","Karhu Trigger",0.0,.2);b("Tower","karhuPulldown","Karhu Pulldown")
        c("SafeWalk","safeWalk","Mode","None","Safe","OnEdge");c("SafeWalk","edgeMode","OnEdge Mode","Stop","Invert","Center")
        n("SafeWalk","edgeMin","Distance min",.05,.5);n("SafeWalk","edgeMax","Distance max",.05,.5)
        for(p in listOf("edgeKeepMin","edgeKeepMax"))n("SafeWalk",p,if(p.endsWith("Min"))"Keep min" else "Keep max",1.0,20.0)
        for(p in listOf("edgeSneakMin","edgeSneakMax"))n("SafeWalk",p,if(p.endsWith("Min"))"Sneak min" else "Sneak max",0.0,20.0)
        b("SafeWalk","edgeJump","Jump")
        b("Rotations","considerInventory","ConsiderInventory");c("Rotations","rotationTiming","RotationTiming","Normal","OnTick","OnTickSnap")
        t("BlockItemSelection","disallowed","Disallowed (block IDs)");t("BlockItemSelection","unfavorable","Unfavorable (block IDs)")
        b("AutoBlock","autoBlock","Enabled");b("AutoBlock","alwaysHold","Always");n("AutoBlock","slotResetDelay","SlotResetDelay",0.0,40.0);n("AutoBlock","doNotUseBelowCount","DoNotUseBelowCount",0.0,64.0)
        b("Prediction","prediction","Enabled");n("Prediction","bootstrapBackoff","BootstrapBackoff",0.0,.4)
        n("Prediction","predictionCutoffDistance","PredictionCutoffDistance",0.0,.3);n("Prediction","warmupPlacements","WarmupPlacements",0.0,4.0)
        b("SimulatePlacementAttempts","simulateAttempts","Enabled");b("SimulatePlacementAttempts","failedAttemptsOnly","FailedAttemptsOnly")
        c("SimulatePlacementAttempts","clickTechnique","Technique","Human","Constant")
        n("SimulatePlacementAttempts","cpsMin","CPS min",1.0,100.0);n("SimulatePlacementAttempts","cpsMax","CPS max",1.0,100.0);n("SimulatePlacementAttempts","maxPerTick","MaxPerTick",1.0,5.0)
        b("SprintControl","sprintControl","Enabled");c("SprintControl","clientSprint","Client",*sprint.toTypedArray());c("SprintControl","serverSprint","Server",*sprint.toTypedArray())
        b("Acceleration","acceleration","Enabled");n("Acceleration","speedMultiplier","SpeedMultiplier",.1,3.0);b("Acceleration","accelerationGround","OnlyOnGround")
        b("Strafe","strafe","Enabled");n("Strafe","strafeSpeed","Speed",0.0,5.0);b("Strafe","strafeHypixel","Hypixel");b("Strafe","strafeGround","OnlyOnGround")
        b("StrafeOnJump","strafeOnJump","Enabled")
        for(p in listOf("straightSpeedMin","straightSpeedMax","diagonalSpeedMin","diagonalSpeedMax"))n("StrafeOnJump",p,p,.1,1.0)
        b("SpeedLimiter","speedLimiter","Enabled");n("SpeedLimiter","speedLimit","SpeedLimit",.01,.4)
        b("Blink","blink","Enabled");n("Blink","blinkTimeMin","Time min (ms)",0.0,3000.0);n("Blink","blinkTimeMax","Time max (ms)",0.0,3000.0)
        m("Blink","blinkFlushOn","FlushOn","Place","Towering","Sneaking","NotSneaking","OnGround","InAir")
        b("Eagle","eagle","Enabled");n("Eagle","eagleBlocksMin","BlocksToEagle min",0.0,10.0);n("Eagle","eagleBlocksMax","BlocksToEagle max",0.0,10.0)
        n("Eagle","eagleEdgeMin","EdgeDistance min",.01,1.3);n("Eagle","eagleEdgeMax","EdgeDistance max",.01,1.3);b("Eagle","eagleGround","OnlyOnGround")
        b("Telly","telly","Enabled");c("Telly","tellyReset","ResetMode","Reset","Reverse");n("Telly","straightTicks","Straight",0.0,5.0)
        n("Telly","jumpMin","Jump min",0.0,10.0);n("Telly","jumpMax","Jump max",0.0,10.0);b("Telly","aimOnTower","AimOnTower")
        b("Render","render","Enabled");b("Render","clump","Clump");n("Render","startSize","StartSize",0.0,2.0);n("Render","endSize","EndSize",0.0,2.0)
        for(p in listOf("startCurve","endCurve","fadeInCurve","fadeOutCurve"))c("Render",p,p,*curves.toTypedArray())
        n("Render","inTime","InTime (ms)",0.0,5000.0);n("Render","outTime","OutTime (ms)",0.0,5000.0)
        t("Render","color","Color (#AARRGGBB)");t("Render","outlineColor","OutlineColor (#AARRGGBB)")
    }
    private val access=fields.associate {it.property to ScaffoldSettings::class.java.getDeclaredField(it.property).apply {isAccessible=true}}
    fun validate(value:ScaffoldSettings) {
        for(f in fields) {
            val v=access.getValue(f.property).get(value)
            when(f.kind) {
                "number"->{val n=(v as Number).toDouble();require(n.isFinite()&&n>=f.low-1e-7&&n<=f.high+1e-7)}
                "choice"->require(v in f.choices)
                "multi"->{val selected=v as List<*>;require(selected.size<=f.choices.size&&selected.distinct().size==selected.size&&selected.all {it in f.choices});if(f.property=="godModes")require(selected.isNotEmpty())}
                "toggle"->require(v is Boolean)
                "text"->require(v is String&&v.length<=8192)
            }
        }
    }
}
