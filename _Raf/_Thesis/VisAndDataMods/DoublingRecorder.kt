package _Raf._Thesis.VisAndDataMods

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.indices

class DoublingRecorder(G:NSCLC,val visibleThresh:Int,val RecType:String):NSCLCMod(G) {
    val doublingDays=ArrayList<Int>()
    var lastDoublingSize=0
    fun CountVisible():Int {
        val pop=G.Total(RecType)
        var ct=0
        for(i in G.indices){
            if(pop[i]>visibleThresh){
                ct++
            }
        }
        return ct
    }

    override fun StepPost() {
        val ct=CountVisible()
        if(ct>lastDoublingSize*2){
            doublingDays.add(G.tick)
            lastDoublingSize=ct
        }
    }
    fun RecordDoublingDays(rec:LineRecorderMod){
        for(i in 0 until doublingDays.size){
            rec.Record("doubling$i",doublingDays[i].toDouble())
        }
    }
}