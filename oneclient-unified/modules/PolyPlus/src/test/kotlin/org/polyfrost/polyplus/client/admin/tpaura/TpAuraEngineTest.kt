package org.polyfrost.polyplus.client.admin.tpaura

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.polyfrost.polyplus.client.admin.aiming.AimVector
import org.polyfrost.polyplus.client.admin.combat.TargetSelectorOptions

class TpAuraEngineTest {
    private class Fixture: TpAuraContext<Int>,TpAuraTrip,TpAuraView<Int> {
        val engine=TpAuraEngine<Int>();val o=TpAuraCoreOptions()
        override val trip get()=this
        override val view get()=this
        override var playable=true
        override val interactionRange=3.0
        override var available=true;override var away=false
        override var position=AimVector(0.0,0.0,0.0)
        override var runState: TpAuraRunState?=null
        override var target: Int?=null;override var engaged=false;override var attackPosition: AimVector?=null
        var inRange=false;var destinationInRange=true;var valid=true;var goals=true
        var predictiveClick=true;override var clickTick=true;var faces=true;var item=true;var clickSucceeds=true
        var outcome: TpAuraOutcome=TpAuraOutcome.Searching
        val destination=AimVector(12.5,1.0,6.5)
        val route=TpAuraRoute(Any(),destination,listOf(position,destination),4)
        val candidates=mutableListOf(1,2)
        var requests=0;var dispatches=0;var attacks=0;var returns=0;var undos=0;var resets=0
        var invalids=0;var dones=0;var clears=0;var showReturns=0
        var finish: TpAuraFinish?=null;var lastOrigin: AimVector?=null;var lastLength=0.0
        var lastSteps: TpAuraSteps?=null;var lastAhead=-1;var lastAim: AimVector?=null;var lastGoalRange=0.0
        override fun targets(range: Float,selector: TargetSelectorOptions)=candidates.toList()
        override fun entityId(target: Int)=target
        override fun validate(target: Int)=valid
        override fun inReach(feet: AimVector,target: Int,reach: Double)=if(feet==destination)destinationInRange else inRange
        override fun attackPositions(target: Int,origin: AimVector,reach: Double): List<TpAuraGoal> {
            lastGoalRange=reach;return if(goals)listOf(TpAuraGoal(12,1,6)) else emptyList()
        }
        override fun willClickAt(ticks: Int): Boolean {lastAhead=ticks;return predictiveClick}
        override fun facing(feet: AimVector,target: Int)=faces
        override fun canAttackWithItem()=item
        override fun click(target: Int): Boolean {attacks++;return clickSucceeds}
        override fun aim(target: Int,feet: AimVector){lastAim=feet}
        override fun request(origin: AimVector,goals: List<TpAuraGoal>,maxLength: Double,steps: TpAuraSteps) {
            requests++;lastOrigin=origin;lastLength=maxLength;lastSteps=steps
        }
        override fun poll()=outcome
        override fun dispatch(route: TpAuraRoute,finish: TpAuraFinish): Boolean {
            dispatches++;this.finish=finish;away=finish==TpAuraFinish.HOLD;runState=TpAuraRunState.ACTIVE;return true
        }
        override fun comeBack(): Boolean {returns++;return away}
        override fun showReturn(){showReturns++}
        override fun undo(){undos++;away=false}
        override fun reset(){resets++;runState=null}
        override fun clear(){clears++;target=null;engaged=false;attackPosition=null}
        override fun active(path: List<AimVector>) {assertEquals(route.path,path)}
        override fun invalid(){invalids++}
        override fun done(){dones++}
        fun tick(){engine.tick(o,this)}
        fun arrive(){tick();outcome=TpAuraOutcome.Found(route);tick();runState=TpAuraRunState.DONE;inRange=true;tick()}
    }
    @Test fun `return waits for arrival attacks once and waits for the trip home`() {
        val f=Fixture();f.arrive()
        assertEquals(TpAuraFinish.HOLD,f.finish);assertEquals(TpAuraEngine.Phase.ATTACK,f.engine.phase)
        f.tick();assertEquals(1,f.attacks);assertTrue(f.engaged)
        f.tick();assertEquals(TpAuraEngine.Phase.RETURN,f.engine.phase);assertEquals(1,f.returns)
        f.tick();assertEquals(TpAuraEngine.Phase.RETURN,f.engine.phase)
        f.away=false;f.tick();assertEquals(TpAuraEngine.Phase.IDLE,f.engine.phase);assertEquals(1,f.dones)
    }
    @Test fun `stay lands and keeps attacking beyond the return hold duration`() {
        val f=Fixture();f.o.afterAttack="Stay";f.o.hold=1;f.arrive();repeat(6){f.tick()}
        assertEquals(TpAuraFinish.LAND,f.finish);assertEquals(6,f.attacks);assertEquals(0,f.returns)
    }
    @Test fun `already reachable target skips routing and cannot attack through failed facing or item gates`() {
        val f=Fixture();f.inRange=true;f.o.hold=4;f.tick();assertEquals(0,f.requests)
        f.faces=false;f.tick();f.faces=true;f.item=false;f.tick();f.item=true;f.clickTick=false;f.tick();f.tick()
        assertEquals(0,f.attacks);assertEquals(TpAuraEngine.Phase.IDLE,f.engine.phase)
    }
    @Test fun `predictive click uses route batches and a ten tick wait cannot stall dispatch forever`() {
        val f=Fixture();f.predictiveClick=false;f.tick();f.outcome=TpAuraOutcome.Found(f.route);f.tick()
        assertEquals(4,f.lastAhead);assertEquals(TpAuraEngine.Phase.READY,f.engine.phase)
        repeat(9){f.tick()};assertEquals(0,f.dispatches)
        f.tick();assertEquals(1,f.dispatches);assertEquals(TpAuraEngine.Phase.APPROACH,f.engine.phase)
    }
    @Test fun `lost or invalid player leaves a search and an away engagement returns`() {
        val f=Fixture();f.tick();f.valid=false;f.tick();assertEquals(TpAuraEngine.Phase.IDLE,f.engine.phase)
        f.valid=true;f.arrive();f.playable=false;f.tick();assertEquals(TpAuraEngine.Phase.RETURN,f.engine.phase)
        assertEquals(0,f.attacks)
    }
    @Test fun `unreachable targets are skipped during the forty tick blacklist and failure rests ten ticks`() {
        val f=Fixture();f.tick();f.outcome=TpAuraOutcome.Failed;f.tick()
        assertEquals(1,f.invalids);assertNull(f.target);repeat(9){f.tick()};assertEquals(1,f.requests)
        f.tick();assertEquals(2,f.requests);assertEquals(2,f.target)
        f.engine.disable(f);f.tick();assertEquals(1,f.target)
    }
    @Test fun `setback rejects an engagement and pauses twenty ticks before searching again`() {
        val f=Fixture();f.arrive();f.runState=TpAuraRunState.REJECTED;f.tick()
        assertEquals(TpAuraEngine.Phase.IDLE,f.engine.phase);assertEquals(1,f.invalids)
        repeat(19){f.tick()};assertEquals(1,f.requests)
        f.inRange=false;f.tick();assertEquals(2,f.requests)
    }
    @Test fun `moving target replans from server feet with original detour and movement margins`() {
        val f=Fixture();f.tick();f.outcome=TpAuraOutcome.Found(f.route);f.destinationInRange=false
        f.position=AimVector(5.0,1.0,3.0);f.o.steps.pacing="Instant";f.tick()
        assertEquals(2,f.requests);assertEquals(f.position,f.lastOrigin);assertEquals(60.0,f.lastLength)
        assertEquals(2.5,f.lastGoalRange,.0001);assertSame(f.o.steps,f.lastSteps)
    }
    @Test fun `invalid transport shows return while rotation follows destination then server position`() {
        val f=Fixture();f.predictiveClick=false;f.tick();f.outcome=TpAuraOutcome.Found(f.route);f.tick()
        f.engine.rotationUpdate(f);assertEquals(f.destination,f.lastAim)
        f.predictiveClick=true;f.tick();f.runState=TpAuraRunState.INVALID;f.tick()
        assertEquals(TpAuraEngine.Phase.RETURN,f.engine.phase);assertEquals(1,f.showReturns)
        f.engine.disable(f);assertEquals(1,f.undos);assertEquals(TpAuraEngine.Phase.IDLE,f.engine.phase)
        f.inRange=true;f.tick();f.engine.rotationUpdate(f);assertEquals(f.position,f.lastAim)
    }
    @Test fun `steps retain each upstream pacing and reject invalid lengths or packet limits`() {
        val f=Fixture();assertEquals(listOf("Type","Distance"),f.o.target.priorities)
        for(pacing in listOf("Batches","Burst","Instant")){f.o.steps.pacing=pacing;f.o.validate()}
        f.o.steps.perTick=6;assertThrows(IllegalArgumentException::class.java){f.o.validate()}
        f.o.steps.perTick=5;f.o.steps.length=Float.NaN;assertThrows(IllegalArgumentException::class.java){f.o.validate()}
        f.o.steps.length=9.5f;f.o.validate()
    }
}
