package _Raf._Thesis.GeneralMods

import HAL.GridsAndAgents.Grid3Ddouble
import _Raf._Thesis.*
import java.lang.Math.pow

class CapacityCalc(G:NSCLC,val cap:Double,val exp:Double,var totalExp:Double=1.0) :NSCLCMod(G) {
    var lastUpdateID=-1
    val capField=Grid3Ddouble(G.xDim,G.yDim,G.zDim)
    fun Update() {
        if(G.UpdateCt()!=lastUpdateID) {
            lastUpdateID=G.UpdateCt()
//            capField.SetAll(0.0)
//            for(i in G.indices) {
//
//            }
        for(i in G.indices) capField[i]=pow(1.0-(G.Total("any",i).toDouble())/cap,exp)
        }

    }

    operator fun get(i:Int):Double {
        return capField[i]
    }
}
class CapacityCalc2(G:NSCLC,val cap:Double,val weights:P,val exps:P,var totalExp:Double=1.0) :NSCLCMod(G){
    var lastUpdateID=-1
    val capField=Grid3Ddouble(G.xDim,G.yDim,G.zDim)
    val iWeight=G.AddParam(weights)
    val iExp=G.AddParam(exps)
    fun Update() {
        if(G.UpdateCt()!=lastUpdateID){
            lastUpdateID=G.UpdateCt()
            capField.SetAll(0.0)
            G.ForPops{
                val weight=it.Var(iWeight)
                val exp=it.Var(iExp)
                if(exp!=1.0){
                    if(weight!=1.0) for(i in it) capField[i]=capField[i]+pow((it[i].toDouble()*weight)/cap,exp)
                    else for(i in it){
                        capField[i]=capField[i]+pow(it[i].toDouble()/cap,exp)}
                }
                else{
                    if(weight!=1.0) for(i in it) capField[i]=capField[i]+(it[i].toDouble()*weight)/cap
                    else for(i in it){
                        capField[i]=capField[i]+it[i].toDouble()/cap}
                }
            }

        }
        if(totalExp!=1.0){
            for(i in capField.indices){
                capField[i]=pow(capField[i],totalExp)
            }
        }
    }

    operator fun get(i:Int):Double{
        return capField[i]
    }
}