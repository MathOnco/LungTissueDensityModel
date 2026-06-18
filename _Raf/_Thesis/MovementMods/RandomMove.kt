package _Raf._Thesis.MovementMods

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.P

class RandomMove(G:NSCLC,val moveRates:P):NSCLCMod(G){
//    val iMove=G.popVars.NewVar()
//    override fun Init(){
//        G.MapPopTypes(iMove,moveRates)
//    }
//
//    override fun StepMove() {
//        G.ForPops{
//            val moveRate=it.Var(iMove)
//            if(moveRate>0.0) {
//                for(i in it) it.AddMove(i,moveRate,moveRate,moveRate,moveRate,moveRate,moveRate)
//            }
//        }
//    }
}
