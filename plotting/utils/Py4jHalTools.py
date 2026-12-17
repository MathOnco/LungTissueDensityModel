import collections.abc
import itertools
from multiprocessing.pool import ThreadPool
from multiprocessing import Pool

import matplotlib.colors
import numpy as np
from numba import njit
from scipy.stats import mannwhitneyu
from statannotations.Annotator import Annotator

"""
todo: 
- use atexit to shut down javagateway, 
- do some work to figure out proper design 
- (some kind of static list)

to get the openCommand: 
in java program: 
import py4j.GatewayServer

new GatewayServer(JavaObject).start();
System.out.println("gateway started");

the print statement will tell python that the object is prepared and ready to use

start the program in intellij, copy the compilation/run string, and use that as the openCommand

if process can't start because socket is in use:
default socket is 25333
call: "lsof -i:25333" from terminal
then: "kill pid" where pid is the process that the lsof call names

sensitive resistant tradeoff: evolution as well as pre-existence

think of tradeoffs
"""



from py4j.java_gateway import JavaGateway
import threading
import atexit
import socket
import signal

START_LOCK = threading.Lock()
links=[]
procs=[]
ports={}

def CloseProcs():
    for link in links: link.shutdown()
    for proc in procs: proc.kill()

atexit.register(CloseProcs)


def SystemCloseProcs():
  import subprocess
  #procs=[int(x.split()[-1]) for x in subprocess.check_output('netstat -ano | findstr :25333',shell=True).split(b"\n")]
  try:
      raw=subprocess.check_output('netstat -ano | findstr :25333',shell=True).split(b"\n")
      procs=set([int(s.split()[-1]) for s in raw if len(s)>0])
      for p in procs: subprocess.call(f'taskkill /PID {p} /F')
      return procs
  except:print("couldn't close any procs!")

#def __init__(self,startCommandStr=None,port=25333):


class JavaLink(JavaGateway):
  def __init__(self, startCommandStr=None,port=25333):
    from py4j.java_gateway import GatewayParameters
    from py4j.java_gateway import java_import
    if ports.get(port) is not None:
      super().__init__(gateway_parameters=GatewayParameters(auto_field=True,auto_close=True,port=port))
    else:
      START_LOCK.acquire()
      if startCommandStr is None or self.is_port_in_use(port):
        super().__init__(gateway_parameters=GatewayParameters(auto_field=True,auto_close=True,port=port))
      else:
        import subprocess
        proc= subprocess.Popen(startCommandStr, shell=True, stdout=subprocess.PIPE)
        procs.append(proc)
        while True:
          if proc.stdout.readline()is not None:
            proc.stdout=None
            super().__init__(gateway_parameters=GatewayParameters(auto_field=True,auto_close=True,port=port))
            break
      ports[port]=True
      START_LOCK.release()
    links.append(self)
    java_import(self.jvm,'HAL.Util')
    if threading.current_thread() is threading.main_thread():
      signal.signal(signal.SIGTERM, lambda signum, frame: self.SigtermResponse())

  def SigtermResponse(self):
      CloseProcs()
      self.shutdown()
      exit(0)

  def KillPortProcs(port=25333):
      import subprocess
      raw=subprocess.check_output(f'netstat -ano | findstr :{port}',shell=True).split(b"\n")
      procs=set([int(s.split()[-1]) for s in raw if len(s)>0])
      for p in procs:
          if p!=0: subprocess.call(f'taskkill /PID {p} /F')
      return procs

  def is_port_in_use(self,port):
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
      return s.connect_ex(('localhost', port)) == 0

  def __enter__(self):
    return self

  def __exit__(self,execType,execValue,tb):
      CloseProcs()
      self.shutdown()
#      #self.proc.kill()


  def Close(self):
      CloseProcs()
      self.shutdown()

  def GetNP(self, javaArray):
    data=np.frombuffer(self.jvm.HAL.Util.Py4jDoublesOut(javaArray), dtype=np.float64)
#    data.setflags(write=1)
    if javaArray.getClass().getSimpleName()=="double[][]":
      length=len(javaArray)
      return np.reshape(data,(length,-1))
    return data

  def PutNP(self, data):
    npArray=np.asarray(data,np.float64)
    if len(npArray.shape)==1:
      return self.jvm.HAL.Util.Py4jDoublesIn(npArray.tobytes(order='C'))
    elif len(npArray.shape)==2:
      return self.jvm.HAL.Util.Py4jDoublesIn(npArray.tobytes(order='C'), npArray.shape[0])
    else:raise Exception("numpy array must be of dimension 2 or lower")

  def GetStrings(self,javaArray):
    return list(javaArray)

  def PutStrings(self,strings):
    javaArr=self.new_array(self.jvm.String,len(strings))
    for i,string in enumerate(strings):
      javaArr[i]=string
    return javaArr

## EXPT STUFF

  def _GenExpt(self,JFun):
    exptCt=[0]
    def RunExpt(args):
      print(f"started expt {exptCt[0]} args:\n{args}")
      exptCt[0]+=1
      return JFun(self,args)
    return RunExpt

  def MultiThreadExpts(self,args,JFun,processes=None):
      pool=ThreadPool(processes)
      Run=self._GenExpt(JFun)
      print(f"running {len(args)} experiments")
      if len(args)==1: return [Run(args[0])]
      return pool.map(Run,args)

  def MultiThreadExptsDF(self,inputDF,JFun,processes=None):
    pool=ThreadPool(processes)
    Run=self._GenExpt(JFun)
    inputs=[row for i,row in inputDF.iterrows()]
    print(f"running {len(inputs)} experiments")
    return pool.map(Run,inputs)

  def GridExpt(self,rangeDict,JFun):
    args=list(itertools.product(*rangeDict.values()))
    inputArgs=[dict(zip(rangeDict.keys(),a)) for a in args]
    return args,self.MultiThreadExpts(inputArgs,JFun)

  def ExptToDF(self,inputDf,JFun,GetData,GetLabels,processes=None):
    import pandas as pd
    inputDf["__~~index"]=inputDf.index
    def ExptToDFJFun(J,row):
        out=JFun(J,row[:-1])
        #if(row["__~~index"]==0):return [GetData(J,out),GetLabels(J,out)]
        #else:return [GetData(J,out),None]
        return [GetData(J,out),GetLabels(J,out)]
    inputs=[row for i,row in inputDf.iterrows()]
    outs=self.MultiThreadExpts(inputs,ExptToDFJFun,processes)
    longest=[]
    for out in outs:
        if len(out[1])>len(longest):longest=out[1]
    inputDf=inputDf.drop("__~~index",axis=1)
    return pd.DataFrame(data=[list(inputs[i].drop("__~~index"))+list(o[0]) for i,o in enumerate(outs)],
                      columns=list(inputDf.columns)+list(longest))

  def GridExptToDF(self,rangeDict,JFun,GetData,GetLabels):
      inDF=self.GenGridInputDF(rangeDict)
      return self.ExptToDF(inDF,JFun,GetData,GetLabels)

def Expts(Expt,indfs,outnames,overwrite=False,stitchGifs=True,meltResults=True,nRows=1):
    import os
    import pandas as pd
    if type(indfs) is not list:indfs=[indfs]
    if type(outnames) is not list:outnames=[outnames]
    MultiDFExpt(Expt,indfs,[name+".csv" for name in outnames],overwrite)
#    if stitchGifs:
#        for i,df in enumerate(indfs):
#            if df.reset_index().loc[0,'gifName'] is not None and os.path.exists( df.reset_index().loc[0,'gifName']+".gif"):
#                StitchGifs([p+".gif" for p in df['gifName']],outnames[i]+".gif",removeGifs=True,nRows=nRows)
        #MAY WANT TO MULTITHREAD HERE!
#    CloseProcs()
    if stitchGifs:
        stitches=[]
        for i,df in enumerate(indfs):
            if df.reset_index().loc[0,'gifName']is not None and os.path.exists(df.reset_index().loc[0,'gifName']+".gif"):
                stitches.append((df,i))
        if len(stitches)==1:
            StitchGifs([p+".gif" for p in stitches[0][0]['gifName']], outnames[stitches[0][1]] +".gif", removeGifs=True, nRows=nRows)
        elif(len(stitches)>1):
            for tup in stitches:
                StitchGifs([p+".gif" for p in tup[0]['gifName']], outnames[tup[1]] +".gif", removeGifs=True, nRows=nRows)
#        elif len(stitches)>1:
#            pool=ThreadPool()
#            pool.map(lambda tup:StitchGifs([p+".gif" for p in tup[0]['gifName']], outnames[tup[1]] +".gif", removeGifs=True, nRows=nRows),stitches)

    ##MAY WANT TO MULTITHREAD HERE!
    ret=[MeltData(pd.read_csv(f"{out}.csv")) for out in outnames] if meltResults else [AddExptID(pd.read_csv(f"{out}.csv")) for out in outnames]
    if len(ret)==1: return ret[0]
    return ret

def CustomLegend(filename,labels,colors,isLines=False,title=None,frameOn=False,horizontal=False):
    import matplotlib.pyplot as plt
    import matplotlib.patches as mpatches
    from matplotlib.lines import Line2D
    handles=[]
    if isinstance(isLines,bool): isLines=[isLines for _ in range(len(labels))]
    for i in range(len(labels)):
        handles.append(Line2D([0],[0],color=colors[i],label=labels[i]) if isLines[i]
                       else mpatches.Patch(facecolor=colors[i],edgecolor=colors[i],label=labels[i]))
    ncols=1 if not horizontal else len(handles)
    legend=plt.legend(handles=handles,bbox_to_anchor=(1,1),loc=2,frameon=frameOn,title=title,ncol=ncols)
    plt.draw()
    bbox=legend.get_window_extent().transformed(legend.figure.dpi_scale_trans.inverted())
    if filename is not None:
        plt.savefig(filename+".svg",dpi='figure',bbox_inches=bbox)
        plt.clf()
#    plt.show()

def CustomColorbar(cmap,vmin,vmax,label,ticks=None,labels=None,horizontal=False):
    import matplotlib as mpl
    import matplotlib.pyplot as plt
    norm=mpl.colors.Normalize(vmin=vmin,vmax=vmax)
    cb=mpl.colorbar.Colorbar(plt.gca(),cmap=cmap,norm=norm,orientation="horizontal" if horizontal else 'vertical')
    cb.set_label(label)
    if horizontal and ticks is not None: plt.xticks(ticks,labels)
    if not horizontal and ticks is not None: plt.yticks(ticks,labels)
    return cb

def CustomColorbarSegmented(colors, bounds, label=None, horizontal=False):
    orientation='horizontal' if horizontal else 'vertical'
    import matplotlib as mpl
    import matplotlib.pyplot as plt
    cmap=mpl.colors.ListedColormap(colors)
    cb=mpl.colorbar.Colorbar(plt.gca(),norm=mpl.colors.BoundaryNorm(bounds,cmap.N),cmap=cmap,boundaries=bounds,orientation=orientation)
    cb.set_label(label)

def Fig(path=None, xInches=13.333, yInches=7.5, tightLayout=True, pad_inches=0.05, separateLegend=False,
        type='svg',saveSeparateLegend=False):
    import matplotlib.pyplot as plt
    prevsize = plt.gcf().get_size_inches()
    plt.gcf().set_size_inches(xInches,yInches)
    if isinstance(tightLayout,collections.abc.Sequence):plt.tight_layout(rect=tightLayout)
    elif tightLayout: plt.tight_layout()
    if separateLegend and path is not None:
        legend=plt.gca().get_legend()
        if legend is not None: legend.set_visible(False)
    if path is None:plt.show()
    else: plt.savefig(path+"."+type,pad_inches=pad_inches)
    if separateLegend and path is not None:
        legend=plt.legend(bbox_to_anchor=(1,1),loc=2)
        bbox=legend.get_window_extent().transformed(legend.figure.dpi_scale_trans.inverted())
#        fig.savefig(filename,dpi="figure",bbox_inches=bbox)
#        legend.set_visible(True)
#        fig.canvas.draw()
#        legend.draw(fig.canvas.renderer)
        if saveSeparateLegend: plt.savefig(path+"_Legend"+"."+type,dpi=300,bbox_inches=bbox)
#        plt.savefig(path+"_Legend.svg")
    plt.gcf().set_size_inches(*prevsize)
    plt.clf()

def PageFig(path=None,xFrac=1,yFrac=1,tightLayout=True,pad_inches=0.05,separateLegend=False,saveSeparateLegend=False,type='svg'):
    Fig(path,7.5*xFrac,10*yFrac,tightLayout,pad_inches,separateLegend,saveSeparateLegend=saveSeparateLegend,type=type)

def PptFig(path=None,xFrac=1,yFrac=1,tightLayout=True,pad_inches=0.05,separateLegend=False,saveSeparateLegend=False):
    Fig(path,13.333*xFrac,7.5*yFrac,tightLayout,pad_inches,separateLegend,saveSeparateLegend=saveSeparateLegend)

def QuarterFig(path=None,xInches=None,yInches=None, tightLayout=True, pad_inches=0.05, separateLegend=False,
            type='svg'):
    if xInches is None:xInches= 13.333 / 2
    if yInches is None:yInches= 7.5 / 2
    Fig(path, xInches=xInches, yInches=yInches, tightLayout=tightLayout, pad_inches=pad_inches, separateLegend=separateLegend,
        type=type)

def HalfFigCol(path=None, xInches=None, yInches=None, tightLayout=True, pad_inches=0.05, separateLegend=False,
               type='svg'):
    if xInches is None:xInches= 13.333 / 2
    if yInches is None:yInches= 7.5
    Fig(path, xInches=xInches, yInches=yInches, tightLayout=tightLayout, pad_inches=pad_inches, separateLegend=separateLegend,
        type=type)
def HalfFigRow(path=None, xInches=None, yInches=None, tightLayout=True, pad_inches=0.05, separateLegend=False,
               type='svg'):
    if xInches is None:xInches= 13.333
    if yInches is None:yInches= 7.5 / 2
    Fig(path, xInches=xInches, yInches=yInches, tightLayout=tightLayout, pad_inches=pad_inches, separateLegend=separateLegend,
        type=type)

def SetTickSpacing(spacing,isXAxis=True,ax=None):
    import matplotlib.ticker as plticker
    import matplotlib.pyplot as plt
    if ax is None:ax=plt.gca()
    loc = plticker.MultipleLocator(base=spacing)
    if isXAxis: plt.gca().xaxis.set_major_locator(loc)
    else:plt.gca().yaxis.set_major_locator(loc)



def FirstExpts(Expt,indfs,outnames,overwrite=False):
    import pandas as pd
    if type(indfs) is not list:indfs=[indfs]
    if type(outnames) is not list:outnames=[outnames]
    stitched,work=StitchDFs(indfs,[name+".csv" for name in outnames],overwrite)
    indf=stitched.iloc[[0],:]
    MultiDFExpt(Expt,[indf],None,True)

def Beep():
    import os
    if os.name=='nt':
        import winsound
        duration = 1000  # milliseconds
        freq = 440  # Hz
        winsound.Beep(freq, duration)

def Heatmap(df,rows,cols,values,kwargs={},cbar_kws=None):
    if cbar_kws==None:cbar_kws={'label':values}
    import pandas as pd
    import seaborn as sns
    import matplotlib.pyplot as plt
    ax=sns.heatmap(pd.pivot_table(df,values,rows,cols,aggfunc=np.mean),rasterized=True,cbar_kws=cbar_kws,**kwargs)
    ax.invert_yaxis()
    plt.yticks(rotation=0)
    return ax

def Waterfall(y,x=None,color="blue"):
    if x is None: x=np.arange(0,len(y))
    import seaborn as sns
    import matplotlib.pyplot as plt
    y=y.sort_values(ascending=False).to_numpy()
    zeroId=np.searchsorted(np.flip(y),0,side='right')
    sns.lineplot(y=y,x=x)
    plt.axvline(x=len(y)-zeroId)
    l1=plt.gca().lines[0]
    x1=l1.get_xydata()[:,0]
    y1=l1.get_xydata()[:,1]
    plt.gca().fill_between(x1,y1,color=color,alpha=0.3)

def RainbowWaterfall(y,lineColor,fillColors,breaks=None,x=None):
    if breaks is None: breaks=[]
    import seaborn as sns
    import matplotlib.pyplot as plt
    breaks.append(max(y))
    if x is None: x=np.arange(0,len(y))
    y=y.sort_values(ascending=False).to_numpy()
    zeroId=np.searchsorted(np.flip(y),0,side='right')
    sns.lineplot(y=y,x=x,color=lineColor,linestyle='')
    plt.axvline(x=len(y)-zeroId,color=lineColor)
    breakIds=[np.searchsorted(np.flip(y),v,side='right') for v in breaks]
    startId=0
    for i,endId in enumerate(breakIds):
        l1=plt.gca().lines[0]
        x1=l1.get_xydata()[startId:endId,0]
        y1=l1.get_xydata()[startId:endId,1]
        plt.gca().fill_between(x1,y1,color=fillColors[i])
        startId=endId


def GroupbyCounts(df,*cols,countName='count'):
    return df.groupby(list(cols)).size().reset_index(name='count')

def FacetHeatmap(facetgrid,rows,cols,values,kwargs={}):
    def Facet(data,color):
        Heatmap(data,rows,cols,values,kwargs)
    facetgrid.map_dataframe(Facet)
    facetgrid.set_axis_labels(cols,rows)

@njit
def _LinRegHelper(divsX,divsY,heatmapDivs,params):
    heatmap = np.zeros((heatmapDivs, heatmapDivs))
    for xId, xVal in enumerate(divsX):
        for yId, yVal in enumerate(divsY):
            heatmap[xId, yId] = params[0] + params[1] * xVal + params[2] * yVal
    return heatmap


def LinReg(data, x, y, kwargs={}, heatmapDivs=100, padding=0.01,scatter_kws={},rsqOnly=True):
    import statsmodels.api as sm
    import seaborn as sns
    import pandas as pd
    import matplotlib.pyplot as plt
    scatter_kws_default={"color": "black"}
    scatter_kws_default.update(scatter_kws)
    inputs=data[x]
    X=sm.add_constant(inputs)
    est=sm.OLS(data[y], X)
    fit=est.fit()
    label=f"rsq={'%.2f' % fit.rsquared}" if rsqOnly else f"y={'%.3f' % fit.params[1]}x+{'%.3f' % fit.params[0]} rsq={'%.2f' % fit.rsquared}"
    print(fit.summary())
    if isinstance(inputs,pd.Series) or len(inputs.columns)==1:
        ax = sns.regplot(x=inputs, y=data[y], scatter_kws=scatter_kws_default,
                         line_kws={'label': label,
                                   "color": "red"}, ci=None, **kwargs)
        ax.legend()
    elif len(inputs.columns)==2:
        x2=inputs.iloc[:,0]
        y2=inputs.iloc[:,1]
        xmin=np.min(x2)-(np.max(x2)-np.min(x2))*padding
        xmax=np.max(x2)+(np.max(x2)-np.min(x2))*padding
        ymin=np.min(y2)-(np.max(y2)-np.min(y2))*padding
        ymax=np.max(y2)+(np.max(y2)-np.min(y2))*padding
        divsX=np.linspace(xmin,xmax,num=heatmapDivs)
        divsY=np.linspace(xmin,xmax,num=heatmapDivs)
        heatmap=_LinRegHelper(divsX,divsY,heatmapDivs,np.array(fit.params)).transpose()
        ax=sns.heatmap(data=heatmap,rasterized=True,cmap='binary_r',cbar_kws={'label':f"{y}={'%.3f' % fit.params[1]}x+{'%.3f' % fit.params[2]}y+{'%.3f' % fit.params[0]} rsq={'%.2f' % fit.rsquared}"})
        ax.invert_yaxis()
        plt.xticks(np.arange(0,len(divsX))[5::10],['%.3f' % x for x in divsX[::10]])
        plt.yticks(np.arange(0,len(divsY))[5::10],['%.3f' % y for y in divsY[::10]])
        sns.scatterplot(x=((x2-xmin)/(xmax-xmin))*heatmapDivs, y=((y2-ymin)/(ymax-ymin))*heatmapDivs, hue=data[y], palette='coolwarm', linewidth=1, edgecolor='black')
#        sns.scatterplot(x=x2,y=y2,hue=df[y])

#    slope,intercept,r_value,p_value,std_err=stats.linregress(df[x],df[y])
#    ax.legend()

 #   ax=sns.regplot(x,y,df,line_kws={'label':f"y={'%.2f'%slope}x+{'%.2f'%intercept} rsq={'%.2f'%r_value**2}"},scatter=False, ci=None)
 #   sns.lmplot(x,y,df,ci=None,fit_reg=False,legend=False,**kwargs)
    #ax=sns.regplot(x,y,df, line_kws={'label':f"y={'%.2f'%slope}x+{'%.2f'%intercept} rsq={'%.2f'%r_value**2}"},scatter=False,ci=None,ax=g.axes[0,0])
 #   ax.legend()


#round(n,2)
def ReformatTicks(reformatX=True,reformatY=True):
  import matplotlib.pyplot as plt
  if reformatX:
    xformat=plt.gca().xaxis.get_major_formatter().seq
    plt.xticks(plt.xticks()[0],["{:.2e}".format(n) for n in xformat])
  if reformatY:
    yformat=plt.gca().yaxis.get_major_formatter().seq
    plt.yticks(plt.yticks()[0],["{:.2e}".format(n)  for n in yformat])

def SupTitle(title,top=0.9):
    import matplotlib.pyplot as plt
    plt.gcf().subplots_adjust(top=top)
    plt.suptitle(title)

def PermutationLists(*ranges):
    entries=list(itertools.product(*ranges))
    out=[[] for i in range(len(entries[0]))]
    for entry in entries:
        for i,val in enumerate(entry):
            out[i].append(val)
    return out


def PermutationDF(rangeDict, setValueDict=None):
  import pandas as pd
  for key in rangeDict:
      if type(rangeDict[key]) is not list: rangeDict[key]=[rangeDict[key]]
  args=list(itertools.product(*rangeDict.values()))
  out=pd.DataFrame(data=args,columns=rangeDict.keys(),dtype=object,index=None)
  if setValueDict:
      for k,v in setValueDict.items(): out[k]=v
  return out.reset_index(drop=True)

#def DFFunGenerator(startstr,GetData,GetLabels):
#    def Generator(JFun):
#      return SaveExptsDFFun(startstr,JFun,GetData,GetLabels)
#    return Generator

def StitchDFs(inputDFs,paths=None,overwrite=False):
    import os
    import pandas as pd
    if overwrite==True or paths==None: work=[True for _ in inputDFs]
    elif type(overwrite) is list: work=[False if overwrite[i]==False and os.path.exists(path) else True for i,path in enumerate(paths)]
    else:work=[False if os.path.exists(path) else True for path in paths]
    allInputs=[]
    for i in range(len(work)):
        if work[i]: allInputs.append(inputDFs[i])
    if len(allInputs)==0:return None,work
    return pd.concat(allInputs),work

def MultiDFExpt(Expt,inputDFs,paths=None,overwrite=False):
    row=0
    out=[]
    stitched,work=StitchDFs(inputDFs,paths,overwrite)
    if stitched is None:return []
    raw=Expt(stitched,None)
    for i,df in enumerate(inputDFs):
        if work[i]:
            subdf=raw.iloc[row:row+len(df.index)]
            out.append(subdf)
            row+=len(df.index)
            if paths is not None: subdf.to_csv(paths[i],index=None)
    #    elif paths!=None: out.append(pd.read_csv(paths[i]))
    return out


def MakeExpt(startstr, JFun, GetData, GetLabels,processes=None):
  import pandas as pd
  import os
  def Expt(inputDF=None, path=None, overwrite=False):
    if(inputDF is None or (not overwrite and (path is not None and os.path.exists(path)))): raw=pd.read_csv(path)
    else:
      J=JavaLink(startstr)
      raw=J.ExptToDF(inputDF,JFun,GetData,GetLabels,processes)
      if(path is not None): raw.to_csv(path,index=None)
#      J.Close()
    return raw
  return Expt

def PossiblyCombineDFs(dfs,meltLabels,keepLabels):
    for i,key in enumerate(meltLabels):
        if i==0:df0=dfs[key]
        elif not df0[keepLabels].equals(dfs[key][keepLabels]):return dfs
    for key in meltLabels[1:]: df0[key]=dfs[key][key]
    df0=df0[~(df0[meltLabels].isna().all(1))]
    return df0

def AddExptID(raw):
    assert (not (set(raw.columns) & {'ExptID'})), f"raw Dataframe cannot contain 'ExptID': {raw.columns}"
    raw['ExptID'] = raw.index
    return raw

def MeltData(raw):
    import pandas as pd
    assert (not (set(raw.columns) & {'ExptID', 'Label', 'Day'})), f"raw Dataframe cannot contain 'ExptID', 'Label', or 'Day': {raw.columns}"
    TICK = 0; ORIG = 1; LABEL = 2
    splits = []
    labeledRaw = raw.copy()
    labeledRaw['ExptID'] = labeledRaw.index
    meltLabels=[];keepLabels=[]
    for col in raw.columns:
      splitID = col.rfind("~")
      if splitID == -1:keepLabels.append(col)
      else:
          split=[int(col[splitID + 1:]), col, col[0:splitID]]
          splits.append(split)
          if split[2] not in meltLabels:meltLabels.append(split[2])
    dfs = {}
    for label in meltLabels:
      ticks = {}
      for split in splits:
        if split[LABEL] == label: ticks[split[ORIG]] = split[TICK]
      dfs[label] = pd.melt(labeledRaw, id_vars=list(keepLabels) + ['ExptID'], value_vars=ticks.keys(), var_name='Label',
                           value_name=label)
      dfs[label]['Day'] = dfs[label]['Label'].apply(lambda s: ticks[s])
    return PossiblyCombineDFs(dfs,meltLabels,keepLabels)

def GetFrames(gifs):
    lengths=[gif.get_length() for gif in gifs]; maxLength=max(lengths)
    out=[]
    nextFrames=[None for _ in range(len(gifs))]
    for j in range(maxLength):
        for i in range(len(gifs)):
            if j<lengths[i]: nextFrames[i]=gifs[i].get_next_data()
        out.append([frame for frame in nextFrames])
    return out


def StitchGifs(gifPaths, outpath, nRows=1, removeGifs=False):
    import imageio
    gifs=[imageio.get_reader(path) for path in gifPaths]
    out=imageio.get_writer(outpath)
#    nframes=min([gif.get_length() for gif in gifs])
    frames=GetFrames(gifs)
    nframes=max([gif.get_length() for gif in gifs])
    if nRows==1:
        for frame in frames: out.append_data(np.hstack(frame))
    elif len(gifPaths)==nRows:
        for frame in frames: out.append_data(np.vstack(frame))
    else:
        frames=np.array(frames)
        shapedFrames=np.reshape(frames, (frames.shape[0],nRows, len(gifs) // nRows,frames.shape[2],frames.shape[3],frames.shape[4]))
        for i in range(nframes):
            out.append_data(np.vstack([np.hstack(shapedFrames[i,y]) for y in range(shapedFrames.shape[1])]))
    for gif in gifs: gif.close()
    out.close()
    if removeGifs:
        import os
        for path in gifPaths:os.remove(path)

def SVGtoPNG(names):
    from cairosvg import svg2png
    for name in names: svg2png(file_obj=open(f"{name}.svg","r"),write_to=f"{name}.png")

def TensorBoard():
    import os
    os.system("tensorboard.exe --logdir=runs")

def DefaultExpt(winstr,fname,processes=None):
    return MakeExpt(winstr,lambda J,r:getattr(J,fname)(*r),lambda J,o:o.GetData(),lambda J,o:o.GetHeaders(),processes)

def ZipDF(columns,*args):
    import pandas as pd
    return pd.DataFrame(dict(zip(columns,args)))

def ZipPermuteDF(columns,*args):
    return PermutationDF(dict(zip(columns,args)))

def PermuteDfRows(*dfs):
    for df in dfs:
        if '~~~key~~~' in df.columns:
            raise Exception("~~~key~~~ already in columns, Permuting Df rows won't work!")
    for df in dfs: df['~~~key~~~']=0
    out=dfs[0]
    for df in dfs[1:]:
        out=out.merge(df,on='~~~key~~~',how='outer').drop("~~~key~~~",axis=1)
    return out

def FixAxesTicks(ax,sigFigs=3):
    import matplotlib.ticker as mtick
    ax.xaxis.set_major_formatter(mtick.FormatStrFormatter(f'%.{sigFigs-1}e'))
    ax.yaxis.set_major_formatter(mtick.FormatStrFormatter(f'%.{sigFigs-1}e'))



def Names(name,num):
    try:
        return [f"{name}{i}" for i in num]
    except:
        return [f"{name}{i}" for i in range(num)]

class GifProc():
    def __init__(self,gifPath,boxSize=(30*4)):
        import imageio
        gif=imageio.get_reader(gifPath)
        self.nFrames=gif.get_length()
        self.boxSize=boxSize
        self.data=[]
        for i in range(self.nFrames):
            next=gif.get_next_data()
            next=next[:,:,:3]
            self.data.append(next)
        self.data=np.array(self.data)

    def __len__(self):
        return self.nFrames

    def PullBox(self,frame,row,col,rowEnd=None,colEnd=None):
        if rowEnd is None: rowEnd=row+1
        if colEnd is None: colEnd=col+1
        return self.data[frame,row*self.boxSize:rowEnd*self.boxSize,col*self.boxSize:colEnd*self.boxSize]

    def SaveBox(self,path,frame,row,col,rowEnd=None,colEnd=None):
        import imageio
        imageio.imwrite(path,self.PullBox(frame,row,col,rowEnd,colEnd))#make sure to put format in path

    def SaveBoxes(self,path,row,col,rowEnd=None,colEnd=None):
        import os
        if not os.path.exists(path): os.mkdir(path)
        for i in range(self.nFrames):
            self.SaveBox(f"{path}/frame{i}.png",i,row,col,rowEnd,colEnd)

def GetRawLungData(path):
    out=[]
    with open(path) as f:
        for line in f:
            out.append(line)
    data=np.fromstring(out[0],dtype=int,sep=",")
    shape=data[0:3]
    print(shape)
    data=data[3:]
    data=data.reshape(shape)
    return data

def LastDayRows(data):
    return data.groupby('ExptID').apply(lambda df: df[df['Day'] == max(df['Day'])])


def TriDiagonal(length,left,middle,right):
    import sympy
    def _TridiagonalHelper(i,j):
        if (i==j): return middle
        if (i-j==1): return left
        if (i-j==-1): return right
        return 0

    return sympy.Matrix(length,length,_TridiagonalHelper)

def ColumnHeatmapDF(df,figSizeX=None,figSizeY=None,normCols=True):
    import seaborn as sns
    import matplotlib.pyplot as plt
    if figSizeX is None:figSizeX=len(df.columns)*0.8
    if figSizeY is None:figSizeY=len(df.index)*0.5
    plt.figure(figsize=(figSizeX,figSizeY))
    if not normCols:df=df.transpose()
    heatDF=df.copy()
    for name in heatDF.columns:
        col=heatDF[name]
        heatDF[name]=(col-col.min())/(col.max()-col.min())
    if not normCols:
        df=df.transpose()
        heatDF=heatDF.transpose()
    sns.heatmap(heatDF,cmap='YlGnBu_r',annot=df,fmt=".2e",cbar=False)
    plt.tight_layout()


def CPY(expr):
    import pyperclip
    from sympy import latex
    pyperclip.copy(latex(expr))
    return expr

def LogSpace(start,stop,num):
    start=np.log10(start)
    stop=np.log10(stop)
    return 10**np.linspace(start,stop,num)

def PvalToAsterisks(pvalue):
    if pvalue <= 0.0001:
        return "****"
    elif pvalue <= 0.001:
        return "***"
    elif pvalue <= 0.01:
        return "**"
    elif pvalue <= 0.05:
        return "*"
    return "ns"

def AddPvalues(data,x,y,plotType,ax=None,verbose=True):
    df=data.copy()
    df[x]=df[x].astype(str)
    import matplotlib.pyplot as plt
    from itertools import combinations
    if ax==None:ax=plt.gca()
    groups=df[x].unique()
#    strGroups=list(combinations([str(g) for g in groups],2))
    pairs=list(combinations(groups,2))
    pvals=[mannwhitneyu(df[df[x]==p[0]][y],df[df[x]==p[1]][y],nan_policy='omit') for p in pairs]
    pvals=[pval[1] for pval in pvals]
    if verbose: pvals=[f'p={pval:.2e} ({PvalToAsterisks(pval)})' for pval in pvals]
    else:pvals= [f'({PvalToAsterisks(pval)})' for pval in pvals]
    annot=Annotator(ax,pairs,plotType,data=df,x=x,y=y)
    annot.set_custom_annotations(pvals)
    annot.annotate()

def PlotColsDf(df,*removeChars):
    import re
    newCols=[]
    for col in df.columns:
        for char in removeChars:
            col=col.replace(char,"")

        col=re.sub(' +',' ',re.sub('_',' ',re.sub('([0-9]+)',r' \1', re.sub('([A-Z][a-z]+)',r' \1',re.sub('([A-Z]+)',r' \1',col)))))
        #col=re.sub('([A-Z]+[a-z]+),',r' \1',col)
        newCols.append((col[0].upper()+col[1:]).strip())
    newDf=df.copy(deep=False)
    newDf.columns=newCols
    return newDf

def SetPlotFormat(fontSize=11):
    import matplotlib.pyplot as plt
    import matplotlib
#    sns.set_style(style='white')
    plt.rcParams.update({'axes.titlesize':'medium'})
    plt.rcParams.update({'figure.titlesize':'medium'})
    plt.rc("axes.spines",top=False,right=False)
    matplotlib.rcParams['font.family']='Calibri'
    matplotlib.rcParams['font.size']=fontSize
    matplotlib.rcParams['figure.dpi']=140
    matplotlib.use('agg', force=True)
#    plt.interactive(False)
#    matplotlib.rcParams['legend.frameon']=False

def RemoveLegendTitle(ax=None):
    import matplotlib.pyplot as plt
    if ax is None:ax=plt.gca()
    handles,labels=ax.get_legend_handles_labels()
    ax.legend(handles=handles[0:],labels=labels[0:])

def ColorHistplot(ax,cmap):
    import matplotlib.pyplot as plt
    import seaborn as sns
    patches=ax.patches
    palette=sns.color_palette(cmap,len(patches))
    for i,patch in enumerate(patches):
        patch.set_facecolor(palette[i])

def Filter(df, **colVals):
    for i,col in enumerate(colVals):
        vals=colVals[col]
        if isinstance(vals,(list,tuple)): conditions=(df[col].isin(vals)) if i==0 else (conditions)&(df[col].isin(vals))
        else: conditions= (df[col]==vals) if i==0 else (conditions)&(df[col]==vals)
        s=np.sum(conditions)
        if(s==0):
            print(f"col {col} and vals {vals} caused conditions to shrink to 0!")
            break
    return df[conditions]

def FolderToDataFrame(path):
    import os
    import pandas as pd
    data=[]
    for f in os.listdir(path):
        if f[-4:] == ".csv":
            df=pd.read_csv(rf"{path}\\{f}")
            df['dataFile']=f
            data.append(df)
    return pd.concat(data,ignore_index=True)
