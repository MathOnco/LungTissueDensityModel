package _Raf._Thesis.VisAndDataMods

import HAL.Gui.OpenGL3DWindow
import HAL.Rand
import HAL.Util
import HAL.Util.*
import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.XYZiter
import java.io.File

class Vis3D(G:NSCLC,xPix:Int,yPix:Int,val DrawRad:((i:Int,x:Int,y:Int,z:Int)->Double)?=null,val DrawColor:(i:Int,x:Int,y:Int,z:Int)->Int):NSCLCMod(G){
    val win= OpenGL3DWindow(xPix, yPix, G.xDim, G.yDim, G.zDim)
    override fun StepPost(){
        win.ClearBox(BLACK,WHITE)
        win.DrawAlpha {i,x,y,z->
            var rad=-1.0
            if(DrawRad!=null) rad=DrawRad!!(i,x,y,z)
            else{
                val alpha=Util.GetAlpha(DrawColor(i,x,y,z))
                if(alpha>0) rad=0.5
            }
            if(rad>0) {
                //win.Circle(x+0.5,y+0.5,z+0.5,rad,DrawColor(x,y,z))
                win.Voxel(x,y,z,rad,DrawColor(i,x,y,z))
            }
        }
        win.Update()
        if(win.IsClosed()){
            System.exit(1)
        }
    }

    override fun End(){
        win.Close()
    }
}

class HollowTumor(G:NSCLC,xPix:Int,yPix:Int,val HollowRadThresh:Double,val DrawRad:(x:Int,y:Int,z:Int)->Double,val DrawColor:(x:Int,y:Int,z:Int)->Int):NSCLCMod(G){
    val win=OpenGL3DWindow(xPix,yPix,G.xDim,G.yDim,G.zDim)
    val drawRads=DoubleArray(win.length)
//    val tumorMask=BooleanArray(G.length)
    val scratch=BooleanArray(G.length)
    val scratch2=ArrayList<Int>()
    val hood=Util.MooreHood3D(false)
    override fun StepPost(){
        win.ClearBox(WHITE,BLACK)
        win.XYZiter{x,y,z->
            drawRads[win.I(x,y,z)]=DrawRad(x,y,z)
        }
//        G.BorderFindMask(tumorMask,hood,scratch,scratch2,0){i,x,y,z->drawRads[i]>HollowRadThresh}
        for(i in 0 until win.length){
            if(drawRads[i]<HollowRadThresh){
                val x=win.ItoX(i);val y=win.ItoY(i);val z=win.ItoZ(i)
                win.Circle(x+0.5,y+0.5,z+0.5,drawRads[i],DrawColor(x,y,z))
            }
        }
        win.Update()
        if(win.IsClosed()){
            System.exit(1)
        }
    }
    override fun End(){
        win.Close()
    }
}
class Save3D(G:NSCLC,xPix:Int,yPix:Int,val gifName:String,val SaveFrame:(Int)->Boolean,val DrawRad:((i:Int,x:Int,y:Int,z:Int)->Double)?=null,val DrawColor:(i:Int,x:Int,y:Int,z:Int)->Int):NSCLCMod(G){
    val win= OpenGL3DWindow(xPix, yPix, G.xDim, G.yDim, G.zDim)
    init{
        win.AddLight(RGBA(0.1,0.1,0.1,1.0),RGBA(1.0,1.0,1.0,1.0),0.0,20.0,20.0)
        val f=File("${gifName}3D")
        f.mkdir()
    }
    fun GenFrame(){
        win.Clear(BLACK)
//            win.ShineLight(20.0,40.0,-80.0)
        val x=G.mn.Int(50)-10
        val y=G.mn.Int(50)-10
        val z=G.mn.Int(50)-10
        win.ShineLight(14.5,14.5,-3.0)
        win.DrawAlpha {i,x,y,z->
            var rad=-1.0
            val color=DrawColor(i,x,y,z)
            if(DrawRad!=null) {
                rad=DrawRad!!(i,x,y,z)
            } else {
                if(GetAlpha(color)>0)rad=0.5
            }
            if(rad>0) {
                win.VoxelLight(x,y,z,rad,color)
            }
        }
        //win.ShineLight(G.xDim/2.0,G.yDim/2.0,-5.0)
        //win.ShineLight(G.ItoX(G.tick).toDouble(),G.ItoY(G.tick).toDouble(),G.ItoZ(G.tick).toDouble());
        //win.ShineLight(x.toDouble(),y.toDouble(),z.toDouble());
        //println("$x,$y,$z")
        //println("${G.ItoX(G.tick).toDouble()},${G.ItoY(G.tick).toDouble()},${G.ItoZ(G.tick).toDouble()}")
        win.Update()
        if(win.IsClosed()) {
            System.exit(1)
        }
        win.ToPNG("${gifName}3D/${gifName}${G.tick}.png")
    }
    override fun StepPost(){
        if(SaveFrame(G.tick)) {
            GenFrame()
        }
    }

    override fun End(){
        win.Close()
    }
}
