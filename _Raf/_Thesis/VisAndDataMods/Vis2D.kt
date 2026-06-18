package _Raf._Thesis.VisAndDataMods

import HAL.Gui.*
import HAL.Util
import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import java.lang.IllegalArgumentException

class Vis2D(G:NSCLC,val layers:IntArray,val scaleFactor:Int=3,val show:Boolean=true,val name:String?,val recordFreq:Int=-1,val drawBars:Boolean=true):NSCLCMod(G){
    private val drawNames=ArrayList<String>()
    private val drawFuns=ArrayList<(Int,Double,Double)->Int>()
    private val colorBars=ArrayList<((Double,Double,Double)->Int)?>()
    private val barMins=ArrayList<Double>()
    private val barMaxs=ArrayList<Double>()
    private val barMinFns=ArrayList<()->Double>()
    private val barMaxFns=ArrayList<()->Double>()
    private val PreDraws=ArrayList<(()->Unit)?>()
    private val PostDraws=ArrayList<((g:UIGridView,z:Int)->Unit)?>()
    private val GridViews=ArrayList<Array<UIGridView>?>()
    private var vis:UIGrid?=null
    var win:UIWindow?=null
    private var tickCounter:UILabel?=null
    private var gif:GifMaker?=null
    fun AddDraw(name:String="",BarMin:()->Double,BarMax:()->Double,BarColor:((v:Double,min:Double,max:Double)->Int)?=null,Draw:(i:Int,min:Double,max:Double)->Int,PreDraw:(()->Unit)?=null,PostLayer:((g:UIGridView,z:Int)->Unit)?=null){
        assert(vis==null)
        drawNames.add(name)
        drawFuns.add(Draw)
        colorBars.add(BarColor)
        barMinFns.add(BarMin)
        barMaxFns.add(BarMax)
        barMins.add(BarMin())
        barMaxs.add(BarMax())
        PreDraws.add(PreDraw)
        PostDraws.add(PostLayer)
    }
    override fun Init(){
        val drawingBar=drawBars && colorBars.fold(false){b,F -> b||F!=null}
        vis=UIGrid(if(drawingBar)layers.size*G.xDim+38 else layers.size*G.xDim,drawFuns.size*G.yDim,scaleFactor,layers.size+2,drawFuns.size)
        if(drawingBar) {
            for(i in colorBars.indices) {
                val j=colorBars.size-i-1
                val C=colorBars[j]
                if(C!=null) {
                    Util.DrawColorBar(vis,G.xDim*layers.size+1,(G.yDim)*i,4,G.yDim-1,barMins[j],barMaxs[j],2) {C(it,barMins[j],barMaxs[j])}
                }
                vis!!.SetString(drawNames[j],G.xDim*layers.size+6,G.yDim*i+G.yDim/2,Util.WHITE,Util.BLACK,7,1)
                GridViews.add(if(PostDraws[i]!=null) Array(layers.size) {UIGridView(vis,G.xDim,G.yDim,it*G.xDim,j*G.yDim)} else null)
            }
        }
        if(show){
            tickCounter=UILabel("Day_____")
            win=UIWindow(false,null)
            win?.let {
                it.AddCol(0,tickCounter)
                for(name in drawNames) it.AddCol(0,name)
                for((i,layer) in layers.withIndex()) it.AddCol(i+1,layer.toString())
                if(drawingBar)it.AddCol(layers.size+2,"")
                it.AddCol(1,vis)
                it.RunGui()
            }
        }
        if(recordFreq>0&&name!=null) gif=GifMaker("$name.gif",0,true)
    }

    fun Draw(){
        val drawingBar=drawBars && colorBars.fold(false){b,F -> b||F!=null}
        tickCounter?.SetText("Day ${G.tick}")
        vis?.let{
            for((iy,F) in drawFuns.reversed().withIndex()){
                val j=barMins.size-iy-1
                if(drawingBar) {
                    val C=colorBars[j]
                    if(C!=null) {
                        val newMin=barMinFns[j]()
                        val newMax=barMaxFns[j]()
                        if(newMin!=barMins[j]||newMax!=barMaxs[j]) {
                            barMins[j]=newMin
                            barMaxs[j]=newMax
                            Util.ChangeColorBarMinMax(vis,G.xDim*layers.size+1,(G.yDim)*iy,4,G.yDim-1,newMin,newMax,2)
                        }
                    }
                }
                if(PreDraws[j]!=null){
                    PreDraws[j]!!()
                }
                    for((ix,z) in layers.withIndex()){
                    for(x in 0 until G.xDim){
                        for(y in 0 until G.yDim){
                            val i=G.I(x,y,z)
                            it.SetPix(ix*G.xDim+x,iy*G.yDim+y,F(i,barMins[j],barMaxs[j]))
                        }
                    }
                    if(PostDraws[j]!=null){
                        PostDraws[j]!!(GridViews[j]!![ix],z)
                    }
                }
            }
        }
    }

    fun ToPNG(pngName:String?=null){
        val pngTitle= (pngName ?: name) ?: throw IllegalArgumentException("PNG must have a name!")
        Draw()
        vis!!.ToPNG("${pngTitle}_${G.tick}.png")
    }

    override fun End(){
        gif?.Close()
        win?.Close()
    }

    override fun StepPost() {
        if(show || (recordFreq>0 && G.tick%recordFreq==0)) Draw()
        if(recordFreq>0 && G.tick%recordFreq==0) gif?.AddFrame(vis)
    }
}