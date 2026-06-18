package _Raf._Thesis.MovementMods

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.P

class DensityDepRandomMove(G:NSCLC, val moveRates:P, val capacity:Double, minimum:Double=0.0):NSCLCMod(G){
//    val iMove=G.popVars.NewVar()
//    val minimum=if(minimum>=0)minimum else 0.0
//    override fun Init(){
//        G.MapPopTypes(iMove,moveRates)
//    }
//
//    override fun StepMove() {
//        val tot=G.Total("any")
//        G.ForPops{
//            val moveRate=it.Var(iMove)
//            if(moveRate>0.0) {
//                for(i in it) it.AddMove(i,it.ItoX(i),it.ItoY(i),it.ItoZ(i)){iFrom, iTo -> max(moveRate*(1.0-tot[iTo]/capacity),minimum)}
//            }
//        }
//    }
}
