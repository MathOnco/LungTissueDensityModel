package _Raf._Thesis.Models

import HAL.GridsAndAgents.AgentGrid3D
import HAL.GridsAndAgents.SphericalAgent3D
import HAL.Gui.OpenGL3DWindow
import HAL.Rand
import HAL.Util.*
import kotlin.collections.ArrayList
import java.lang.IllegalStateException
import java.lang.Math.pow
import java.util.*
import kotlin.math.abs
import kotlin.math.pow

val RAD=0.25;
//around 1/6 scale

class TestCell:SphericalAgent3D<TestCell,CowGrid>(){
    var type:Int=0
    var pos:Int=0
    fun Setup(type:Int,pos:Int):TestCell {
        this.type=type
        this.pos=pos
        this.radius=RAD
        this.xVel=0.0
        this.yVel=0.0
        return this
    }
    fun SetPos():Int {
        val newPos=GetVox()
        val ret=newPos-pos
        pos=newPos
        return ret
    }
    fun GetVox()= (Zpt()/G.sideLen).toInt()

    fun MaintainVox(){
        val iVox=GetVox()
        if(iVox<pos) MovePT(Xpt(),Ypt(),pos*G.sideLen+DOUBLE_EPSILON)
        else if(iVox>pos) MovePT(Xpt(),Ypt(),(pos+1)*G.sideLen-DOUBLE_EPSILON)
    }
}


class CowGrid(val sideLen:Int,val nVoxels:Int,dayTurnoverProb:Double,val pushScalar:Double,val turnsPerDay:Int,val brownian:Double,initPops:DoubleArray):AgentGrid3D<TestCell>(sideLen,sideLen,sideLen*nVoxels,TestCell::class.java,true,true,false) {
    val CowCrossTimes=DoubleArray(nVoxels*2){-1.0}
    val turnover=1.0-(1.0-dayTurnoverProb).pow(1.0/turnsPerDay)
    val volume=sideLen*sideLen*sideLen
    val initPops=IntArray(initPops.size){(initPops[it]*8*volume).toInt()}
    val nTypes=initPops.size/nVoxels
    val totalInitPops=IntArray(nTypes){var sum=0;for(i in 0 until nVoxels){sum+=this.initPops[i+it*nVoxels]};sum}
    val nFluxCols=nTypes*(nVoxels-1)
    val nPopCols=nTypes*nVoxels
    val fluxes=DoubleArray(nFluxCols)
    val data=ArrayList<DoubleArray>(nTypes)
    val totals=DoubleArray(nTypes)
    val brownianScratch=DoubleArray(2)
    val headers=Array(nFluxCols+nPopCols+1) {
        if(it==nFluxCols+nPopCols) "tick"
        else if(it<nFluxCols)"Flux_T${it/(nVoxels-1)}V${it%(nVoxels-1)}"
        else "Pop_T${(it-nFluxCols)/nVoxels}V${(it-nFluxCols)%nVoxels}"
}

    val rng=Rand()
    init{
        for(t in 0 until nTypes){
            for(v in 0 until nVoxels) {
                for(i in 0 until this.initPops[t*nVoxels+v])NewAgentPT(rng.Double(sideLen),rng.Double(sideLen),rng.Double(sideLen)+v*sideLen).Setup(t,v)
            }
        }
    }

    fun LookForCross(tick:Int){
        for(c in this) {
            val i=c.type*nVoxels+c.pos
            if(CowCrossTimes[i]==-1.0) CowCrossTimes[i]=tick.toDouble()
        }
    }

    fun GetAllHeaders():Array<String> {return GetCrossHeaders()+GetHeaders()}

    fun GetAllData():DoubleArray {return GetCrossTimes()+LastRow()}

    fun GetCrossHeaders()=Array(nVoxels*2){"Cross_T${it/nVoxels}V${it%nVoxels}"}

    fun GetCrossTimes():DoubleArray {
        return CowCrossTimes
    }

    fun RecordState(tick:Int){
        val state=DoubleArray(nFluxCols+nPopCols+1)
        System.arraycopy(fluxes,0,state,0,nFluxCols)
        for(c in this) state[nFluxCols+c.type*nVoxels+c.pos]++
        state[nFluxCols+nPopCols]=tick.toDouble()
        data.add(state)
    }

    fun Step(settling:Boolean):Double {
        CleanShuffle(rng)
        if(!settling) {
            Arrays.fill(totals,0.0)
            for(c in this) totals[c.type]++
            for(c in this) {
                if(rng.Double()<turnover) c.Divide(RAD*2.0/3.0,rng).Setup(c.type,c.pos)
                //val myTurn= if(totals[c.type]<totalInitPops[c.type]) turnover-turnover*0.1 else turnover+turnover*0.1
//                val myTurn= if(totals[c.type]<totalInitPops[c.type]) 0.0 else turnover*1.01
                if(totals[c.type]>totalInitPops[c.type] && rng.Double()<turnover*1.01) {
                    c.Dispose()
                }
            }
        }
        var forceSum=0.0
        for(c in this){
            c.ApplyFriction(0.5)
            forceSum+=c.SumForces(RAD*2){o,c2-> pushScalar*o }
            if(brownian>0){
                rng.RandomPointOnCircleEdge(brownian,brownianScratch)
                c.xVel+=brownianScratch[0]
                c.yVel+=brownianScratch[1]
            }
        }
//        if(!settling) Arrays.fill(moves,0.0)
        for(c in this) {
            c.ForceMove()
            if(settling) c.MaintainVox()
            if(!settling) {
                val pos=c.SetPos()
                if(abs(pos)>1) throw IllegalStateException("Cell somehow moved 2 voxels!")
                if(pos!=0) {
                    if(pos==-1) fluxes[c.type*(nVoxels-1)+c.pos]--
                    else fluxes[c.type*(nVoxels-1)+c.pos-1]++
                }
            }
        }
        return forceSum
    }

    fun Draw(win:OpenGL3DWindow,tickPause:Int){
        win.ClearBox(BLACK,WHITE)

        for(c in this) {
            win.Circle(c.Zpt(),c.Ypt(),c.Xpt(),c.radius,CategorialColor(c.type))
//            if(c.type!=c.pos) win.Circle(c.Zpt(),c.Ypt(),c.Xpt(),c.radius/2,Util.CategorialColor(c.type))
//                win.CelSphere(c.Zpt(),c.Ypt(),c.Xpt(),c.radius,Util.CategorialColor(c.type))
        }
        win.Update()
        win.TickPause(tickPause)
    }

    fun GetHeaders()=headers
    fun GetData()=Array(data.size){data[it]}
    fun LastRow()=data[data.size-1]
}

class CellDiffRunner{
    fun Run(sideLen:Int,nVoxels:Int,nSettlingSteps:Int,nSteps:Int,turnover:Double,recordFreq:Int,tickPause:Int,initPops:DoubleArray):CowGrid {
        val win=if(tickPause>=0)OpenGL3DWindow(1000,1000,sideLen*nVoxels,sideLen,sideLen) else null
        val grid=CowGrid(sideLen,nVoxels,turnover,0.15,1,0.0,initPops)
        for(i in 0 until nSettlingSteps){
            grid.Step(true)
            win?.let{ grid.Draw(it,tickPause) }
        }
        for(i in 0 until nSteps){
            grid.Step(false)
            win?.let{ grid.Draw(it,tickPause) }
            if((i+1)%recordFreq==0) grid.RecordState(i)
        }
        win?.Close()
        return grid
    }
}

fun main(){
    //around 10000 cells per domain
    //leave some number of timesteps for "settling"
    //timestep = 1/100 day
    val runner=CellDiffRunner()
//    val grid=runner.Run(8,8,10,100000,0.01,1000000,0,doubleArrayOf(
//            1.0,1.0,1.0,1.0,0.0,0.0,0.0,0.0,
//            0.0,0.0,0.0,0.0,1.0,1.0,1.0,1.0))
//    val pop=30.0
//    run.Run(4,1000,0.02,pop,0.01,doubleArrayOf(pop,0.0,0.0,pop))
//    run.RunDebug(4,10000,0.01,30.0,0.001,arrayOf(30.0,0.0,0.0,30.0),0)
}

