package _Raf._Thesis.InteractionMods

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import kotlin.math.min

class DensityDepKill(G:NSCLC,predType:String,val preyType:String,val MaxRate:(index:Int)->Double):NSCLCMod(G){
    val pred=G.Total(predType)
    val all=G.Total("any")
    override fun StepDivDie() {
        G.ForType(preyType){ for(i in it){
            it.AddDie(i,min(pred[i]*MaxRate(i)/all[i],1.0)) }}
    }
}