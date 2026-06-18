package _Raf._Thesis.InitMods

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import PopGrid

class ScatterCells(G:NSCLC,val cells:PopGrid,val GetPop:(tick:Int)->Int):NSCLCMod(G){
    override fun StepDivDie() {
        val pop=GetPop(G.tick)
//        if(pop>G.length) {
//            G.mn.Setup(GetPop(G.tick))
//            val prob=1.0/G.length
//            for(i in 0 until G.length) cells.Divide(i,G.mn.Sample(prob))
//        }else{
            for(i in 0 until pop){
                cells.Divide(G.rng.Int(G.length),1)
            }
        }
//    }
}