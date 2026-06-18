package _Raf._Thesis.GeneralMods

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import PopGrid

class ProbabilisticTransition(G:NSCLC, val fromType:String, val toPop:PopGrid, val Prob:(index:Int)->Double):NSCLCMod(G){
    override fun StepTrans() {
        G.ForType(fromType) {for(i in it) it.AddTransition(i,toPop,Prob(i))}
    }
}