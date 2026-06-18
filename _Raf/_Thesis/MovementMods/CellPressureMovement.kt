package _Raf._Thesis.MovementMods

import HAL.GridsAndAgents.Grid3Ddouble
import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.P

class CellPressureMovement(G:NSCLC, val grads:Array<Grid3Ddouble>, val pressureMax:Double, val popDenom:Double, randomMoveProb:P, pressureSlope:P, val pressureMin:Double=0.0, val divBonus:Double=0.0):NSCLCMod(G){
//    val totals=G.Total("any")
//    val iS=G.AddParam(pressureSlope)
//    val iD=G.AddParam(randomMoveProb)
//    override fun StepMove() {
//        G.ForPops {
//            val s=it.Var(iS)
//            val d=it.Var(iD)
//            if(d>0) {
//                if(s>0) {
//                    for(i in it) {
//                        it.AddMove(i) {ifrom,j->
//                            val tot=totals[ifrom]
//                            var moveProb=Util.Bound(d-((grads[j].Get(ifrom)*s)/(tot+popDenom)),pressureMin,pressureMax)
//                            if(divBonus>0.0) moveProb+=it.divideProbs[ifrom]*divBonus*moveProb
//                            moveProb
//                        }
//                    }
//                }
//                else for(i in it) it.AddMove(i) {ifrom,j-> d}
//            }
//        }
//    }
}