#!/usr/bin/env python3
"""Render all saved Figure 5B timepoints for selected runs with PyVista/VTK."""
import argparse
import csv
import gzip
from pathlib import Path

import numpy as np
import pyvista as pv

ROOT = Path(__file__).resolve().parents[2]
COLUMNS = ("x", "y", "z", "normal_density", "tumor_population", "mean_glycolysis", "mean_angiogenesis")

# Counter-clockwise exposed faces; keep flat voxel geometry (no smoothing).
FACE_OFFSETS = {
    (0, -1): ((-.5,-.5,-.5),(-.5,-.5,.5),(-.5,.5,.5),(-.5,.5,-.5)),
    (0, 1): ((.5,-.5,-.5),(.5,.5,-.5),(.5,.5,.5),(.5,-.5,.5)),
    (1, -1): ((-.5,-.5,-.5),(.5,-.5,-.5),(.5,-.5,.5),(-.5,-.5,.5)),
    (1, 1): ((-.5,.5,-.5),(-.5,.5,.5),(.5,.5,.5),(.5,.5,-.5)),
    (2, -1): ((-.5,-.5,-.5),(-.5,.5,-.5),(.5,.5,-.5),(.5,-.5,-.5)),
    (2, 1): ((-.5,-.5,.5),(.5,-.5,.5),(.5,.5,.5),(-.5,.5,.5)),
}


def load_snapshot(path):
    fields = {name: np.zeros((30, 30, 30), dtype=np.float32) for name in COLUMNS[3:]}
    with gzip.open(path, "rt", newline="") as handle:
        reader = csv.DictReader(handle)
        if tuple(reader.fieldnames or ()) != COLUMNS:
            raise ValueError(f"Unexpected snapshot header: {path}")
        for row in reader:
            xyz = tuple(int(row[key]) for key in COLUMNS[:3])
            if any(i < 0 or i >= 30 for i in xyz):
                raise ValueError(f"Invalid voxel index in {path}: {xyz}")
            for name, volume in fields.items():
                volume[xyz] = float(row[name])
    return fields


def exposed_mesh(occupancy, selected):
    """Quads only where a selected voxel borders the outside of its volume."""
    vertices = []
    faces = []
    for axis in range(3):
        for sign in (-1, 1):
            adjacent = np.roll(occupancy, -sign, axis=axis)
            edge = [slice(None)] * 3
            edge[axis] = -1 if sign == 1 else 0
            adjacent[tuple(edge)] = False
            positions = np.argwhere(selected & ~adjacent)
            if not len(positions):
                continue
            offsets = np.asarray(FACE_OFFSETS[(axis, sign)], dtype=np.float32)
            quads = positions[:, None, :] + offsets[None, :, :]
            first = len(vertices)
            vertices.extend(quads.reshape(-1, 3))
            ids = np.arange(first, first + len(positions) * 4).reshape(-1, 4)
            faces.extend(np.column_stack((np.full(len(ids), 4), ids)).reshape(-1))
    if not vertices:
        return None
    mesh = pv.PolyData(np.asarray(vertices), np.asarray(faces))
    return mesh.compute_normals(
        cell_normals=True, point_normals=False, consistent_normals=False,
        auto_orient_normals=False, inplace=False,
    )


def render(plotter, fields, label, day):
    tumor = fields["tumor_population"] > 0
    normal = fields["normal_density"] > 0.5
    g = fields["mean_glycolysis"]
    a = fields["mean_angiogenesis"]

    # Keep all lighting in world coordinates and identical across panels.
    # Scene light is directional (positional=False), not a camera headlight.
    plotter.remove_all_lights()
    light = pv.Light(
        position=(75, 90, 65), focal_point=(14.5, 14.5, 14.5),
        color="white", intensity=1.0, positional=False,
        light_type="scene light",
    )
    plotter.add_light(light)

    categories = (
        (normal & ~tumor, normal & ~tumor, "#00ff00", 0.10),
        (tumor, tumor & (g < 1) & (a < 1), "#ffffff", 0.20),
        (tumor, tumor & (g >= 1) & (a < 1), "#db4144", 1.0),
        (tumor, tumor & (g < 1) & (a >= 1), "#3c72d5", 1.0),
        (tumor, tumor & (g >= 1) & (a >= 1), "#b94eb8", 1.0),
    )
    for occupancy, selected, color, opacity in categories:
        mesh = exposed_mesh(occupancy, selected)
        if mesh is not None:
            plotter.add_mesh(
                mesh, color=color, opacity=opacity, lighting=True,
                ambient=0.20, diffuse=0.75, specular=0.12,
                specular_power=18, smooth_shading=False,
                show_edges=False, culling=False,
            )

    # Match the 30-voxel domain exactly to the square image viewport.
    plotter.camera_position = [
        (14.5, 14.5, 105), (14.5, 14.5, 14.5), (0, 1, 0),
    ]
    # Perspective projection restores depth cues. At distance 90.5 from
    # the domain center, fit the front face (z=29.5, half-width=15) exactly
    # inside the square viewport. The back face remains smaller, as expected.
    plotter.camera.parallel_projection = False
    front_distance = 105.0 - 29.5
    plotter.camera.view_angle = float(np.degrees(2 * np.arctan(15.0 / front_distance)))
    # Panel labels belong outside the rendered image, in the assembled figure.


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", type=Path, default=ROOT / "resultsData/figure5B_dt200/jobs")
    parser.add_argument("--output", type=Path, default=ROOT / "plots/figure5B_dt200")
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)

    # Render both threshold snapshots for all twenty realizations.
    from PIL import Image, ImageDraw
    for job in (f"{s}_{r}" for s in range(2) for r in range(1, 11)):
        start, rep = (int(value) for value in job.split("_"))
        folder = args.input / job
        with (folder / "manifest.csv").open(newline="") as handle:
            rows = list(csv.DictReader(handle))
        if len(rows) != 1:
            raise ValueError(f"Expected one manifest row: {job}")
        row = rows[0]
        if row["start"] != ("high" if start == 0 else "low") or int(row["replicate"]) != rep:
            raise ValueError(f"Manifest mismatch: {job}")

        if row["reached_late"] != "true":
            raise ValueError(f"Late threshold not reached: {job}")
        snapshots = [folder / f"day_{int(row[stage + '_day']):06d}.csv.gz" for stage in ("early", "late")]
        if not snapshots:
            raise FileNotFoundError(f"No snapshots found in {folder}")
        image_dir = args.output / "timepoints" / job
        image_dir.mkdir(parents=True, exist_ok=True)
        print(f"{job}: rendering {len(snapshots)} saved timepoints", flush=True)
        manifest_rows = []
        for index, snapshot in enumerate(snapshots, 1):
            day = int(snapshot.name.split("_", 1)[1].split(".", 1)[0])
            image = image_dir / f"day_{day:06d}.png"
            fields = load_snapshot(snapshot)
            plotter = pv.Plotter(off_screen=True, window_size=(430, 430))
            try:
                plotter.set_background("black")
                render(plotter, fields, f"{'High' if start == 0 else 'Low'} {rep}", day)
                plotter.screenshot(str(image))
            finally:
                plotter.close()
            manifest_rows.append({
                "job": job, "start": row["start"], "replicate": rep,
                "seed": row["seed"], "day": day,
                "tumor_voxels": int(np.count_nonzero(fields["tumor_population"])),
                "image": image.name,
            })
            print(f"{job}: {index}/{len(snapshots)} day {day}", flush=True)
        with (image_dir / "index.csv").open("w", newline="") as handle:
            writer = csv.DictWriter(handle, fieldnames=list(manifest_rows[0]))
            writer.writeheader()
            writer.writerows(manifest_rows)
        print(f"{job}: saved {len(manifest_rows)} images in {image_dir}", flush=True)
    for rep in range(1, 11):
        canvas = Image.new("RGB", (860, 920), "black")
        draw = ImageDraw.Draw(canvas)
        for start in range(2):
            folder = args.output / "timepoints" / f"{start}_{rep}"
            with (folder / "index.csv").open(newline="") as handle:
                rows = list(csv.DictReader(handle))
            for stage, row in enumerate(rows):
                x, y = start * 430, stage * 460
                with Image.open(folder / row["image"]) as im:
                    canvas.paste(im, (x, y + 30))
                draw.text((x + 10, y + 8), f"{row['start']} rep {rep:02d} | {5 if stage == 0 else 80}% | day {row['day']}", fill="white")
        canvas.save(args.output / f"rep{rep:02d}.png")


if __name__ == "__main__":
    main()
