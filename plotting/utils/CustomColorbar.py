import matplotlib.pyplot as plt
import matplotlib as mpl

from Py4jHalTools import *

SetPlotFormat()

fig, ax = plt.subplots(figsize=(6, 1))
fig.subplots_adjust(bottom=0.5)

cmap = mpl.cm.viridis
norm = mpl.colors.Normalize(vmin=0, vmax=4)

cb1 = mpl.colorbar.ColorbarBase(ax, cmap=cmap,
                                norm=norm,ticks=[0,4],
                                orientation='horizontal')

#cb1.set_label('density')
Fig("colorbar", 2, 0.5)