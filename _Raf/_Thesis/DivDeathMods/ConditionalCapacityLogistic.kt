package _Raf._Thesis.DivDeathMods

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.P
import _Raf._Thesis.indices
import java.lang.Double.max

class ConditionalCapacityLogistic(G:NSCLC, growthRates:P, capacityProps:P, val refreshDaily:Boolean=false, val totalType:String="any", val CapacityGen:(i:Int)->Double):NSCLCMod(G){
    val iGrowth=G.AddParam(growthRates)
    val iCap=G.AddParam(capacityProps)
    var capField:DoubleArray?=null
    override fun Init() {
        capField=DoubleArray(G.length){CapacityGen(it)}
    }
    override fun StepDivDie() {
        if(refreshDaily) for(i in G.indices) capField!![i]=CapacityGen(i)
        val totals=G.Total(totalType)
        G.ForPops{
            val gr=it.Var(iGrowth)
            val capProp=it.Var(iCap)
            if(gr>=0) {
                for(i in it) {
                    if(capField!![i]>0) {
                        val divProb=gr*(1.0-totals[i]/(capProp*capField!![i]))
                        it.AddDivide(i,max(divProb,0.0))
                    }else it.AddDivide(i,0.0)
                }
            }
        }
    }
}