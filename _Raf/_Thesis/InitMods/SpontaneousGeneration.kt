package _Raf._Thesis.InitMods

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.indices
import PopGrid
import java.lang.Integer.max

class SpontaneousGeneration(G:NSCLC,val t:PopGrid,val CalcCount:(Int)->Int):NSCLCMod(G){
    override fun StepDivDie(){
        for(i in G.indices){
            t.Divide(i,max(CalcCount(i),0))
        }
    }
}