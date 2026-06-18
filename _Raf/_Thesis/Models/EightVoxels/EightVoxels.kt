package _Raf._Thesis.Models.EightVoxels

import HAL.Util
import _Raf._Thesis.InitMods.InitCells
import _Raf._Thesis.NSCLC
import _Raf._Thesis.VisAndDataMods.DataRecorder

class EightVoxels {
    fun Run(voxelPop:Int,nSteps:Int,moveRate:Double,moveFrac:Double,divDeathRate:Double,deathDisplacement:Double,saveTest:Boolean=false):DataRecorder {
        //asset setup
        val model=NSCLC(8,1,1)
        val hoodLen=26
        val t0=model.GenPopGrid(listOf("t0","any"),hoodLen)
        val t1=model.GenPopGrid(listOf("t1","any"),hoodLen)

        //behaviors
        InitCells(model,t0) {i,x,y,z->if(i<4) voxelPop else 0}
        InitCells(model,t1) {i,x,y,z->if(i>=4) voxelPop else 0}
        t0.TrackMoves()
        t1.TrackMoves()
//        DFunctionMove(model,dScalar=Params("any" to moveRate)) {moveFrac/(moveFrac+model.Total("any")[it])}
        //RandomMove(model,hashMapOf("any" to moveRate))
//        EightVoxelsDeath(model,voxelPop,deathDisplacement)


        //data recording
        val fluxes=arrayOf(CalcFluxes(model,t0),CalcFluxes(model,t1))
        val nTypes=2
        val nVoxels=8
        val data=ArrayList<DoubleArray>(nTypes)
        val totals=DoubleArray(nTypes)
        val rec=if(saveTest) DataRecorder(model,-1,"EightVoxelTest") else DataRecorder(model,-1)

        for(t in 0 until nTypes) for(v in 0 until nVoxels-1) {
            rec.AddRecording("Flux_T${t}V${v}") {fluxes[t].fluxes[v].toDouble()}
        }
        for(t in 0 until nTypes) for(v in 0 until nVoxels) {
            rec.AddRecording("Pop_T${t}V${v}") {if(t==0) t0.Get(v).toDouble() else t1.Get(v).toDouble()}
        }

        //running
        model.Setup(0)
        for(i in 1 until nSteps) {
            model.Step()
            if((i+1)%100==0) {
                rec.RecordStep()
            }
        }
        model.End()
        return rec
    }
}
//fun main(){
//    val runner=EightVoxels()
//    GatewayServer(runner).start();println("running")
//}