package _Raf._Thesis.VisAndDataMods

import HAL.Gui.GifMaker
import HAL.Gui.UIGrid
import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod

/*
todo essentials:
    - make recording module
    - number of cells
    - average distance to center (spreading rate)
    - record info about tumor at end: surface area at different pops
    - volume at different pops
    - ratio stroma to tumor at different pops
    }
 */
class ImageRecorder(G:NSCLC,val name:String,val xDim:Int,val yDim:Int,val scaleFactor:Int,val recordFreq:Int=0,val Draw:((vis:UIGrid)->Unit)):NSCLCMod(G) {
    val vis=UIGrid(xDim,yDim,scaleFactor)
    val gif=if(recordFreq>0) GifMaker("$name.gif",0,true) else null
    override fun StepPost() {
        if(recordFreq>0&&G.tick%recordFreq==0&&gif!=null) {
            Draw(vis)
            gif.AddFrame(vis)
        }
    }

    override fun End() {
        gif?.Close()
    }

    fun ToPNG(){
        Draw(vis)
        vis.ToPNG("$name${G.tick}.png")
    }
}