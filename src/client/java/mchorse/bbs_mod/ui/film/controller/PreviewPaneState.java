package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.camera.Camera;

/**
 * Per-pane camera mode and independent orbit/free camera state for dual preview.
 */
public class PreviewPaneState
{
    public int pov;
    public final OrbitProjectCameraController orbit;
    public final Camera freeCamera = new Camera();
    public boolean hasFreeCamera;


    public PreviewPaneState(UIProjectController controller, int initialPov)
    {
        this.orbit = new OrbitProjectCameraController(controller);
        this.setMode(initialPov);
    }


    public void setMode(int mode)
    {
        this.pov = mode;
        this.orbit.enabled = mode > 1;
    }
}
