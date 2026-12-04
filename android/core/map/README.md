# :core:map

The map module. It is the only module that may touch MapLibre ([ADR 0003](../../../docs/adr/0003-v1-architecture-and-modules.md)); the rest of the app sees plain data and the interfaces below.

## Public types (package `app.seerah.map`)

- `MapFiles`: the map files on the device.
- `MapStyleSpec`, `ReliefSource`, `ZoomRange`, `MapColours`, `RampStep`: how the style is built.
- `CameraLimits`: where the camera may go.
- `MapCamera`: moves the camera.
- `MapEvent`: rendering events (`FullyRendered`, `FrameRendered`).
- `MapPackageBinding` (`toCameraLimits`, `resolveMapFiles`, `styleCValueRamp`, `toStyleSpec`): converts verified `:core:model` `MapMetadata` (`tile_schema: 1`) into `:core:map` limits, files and styles.
- `MapScene`, `MapPlaceMarker`, `MapEventMarker`, `MapAreaOverlay`, `MapRouteOverlay`, `MapRouteStation`, `MapMovementArrow`, `MapSceneStyle`: immutable scene and style input built strictly from `:core:model` types and plain primitives.
- `MapViewportPadding`, `MapCameraRequest`, `MapCameraSnapshot`, `CameraFramingMath`: clamped camera framing, shot-size zoom/padding resolution, transition selection, and metric scale-bar math.

Its public API exposes only types from `:core:model` (`api(project(":core:model"))`), enforced by `:core:map -X> :core:(?!model$).*`.

## Style builder

`styleJson(files, spec)` (internal) turns `MapFiles` and a `MapStyleSpec` into the MapLibre style document: a sea-coloured background, the `base` vector source's `land` fill and `coast` line layers, and one `relief` layer on top that fades out over `reliefFade`. A `Painted` source is a raster layer; a `Value` source is a Terrarium raster-dem coloured by an elevation ramp, which must be in strictly ascending order (the builder fails fast otherwise). Its tests run under Robolectric because `org.json` is a stub on the plain JVM.

## The map: `SeerahMap`

`SeerahMap(files, style, limits, modifier, onCamera, onEvent, scene, sceneStyle, cameraRequests, onTap, onCameraChange)` is the module's one composable. It hosts a MapLibre Native `MapView` (OpenGL build, version pinned in the catalog) in an `AndroidView`:

- The view is created once with parent-tile prefetching disabled (`setPrefetchZoomDelta(0)`, because tiles are read locally from PMTiles rather than fetched over HTTP); `MapLibre.getInstance` is called before it. The host's lifecycle (`LocalLifecycleOwner`) is forwarded to it; if the lifecycle owner changes, the view is stepped down and follows the new one. Both `ComponentCallbacks2.onTrimMemory` (`TRIM_MEMORY_RUNNING_LOW`, `TRIM_MEMORY_UI_HIDDEN`, and higher levels) and legacy `onLowMemory` forward to `MapView.onLowMemory()` (which invokes native `reduceMemoryUse()`), covered by `LowMemoryCallbacksTest` alongside `StyleJsonTest`. It is destroyed only when it leaves the composition, and no callback reaches the caller after that.
- The style comes from the style builder above; a change of `files` or `style` reloads it while restoring the prior camera position. Content layers (`seerah-areas-fill`, `seerah-areas-label`, `seerah-general-areas`, `seerah-routes`, `seerah-route-stations`, `seerah-movements-line`, `seerah-movements-arrow`, `seerah-places`, `seerah-events`) update their GeoJSON sources and Arabic `Bitmap` style images in place whenever `scene` or `sceneStyle` changes without reloading the style. Progressive route reveal animates station-by-station in follow-along mode and cuts straight to the full segment when reduced motion is enabled. `limits` bound the camera target and the zoom.
- Arabic labels (`MapLabelRenderer`) draw connected script using Android `TextPaint` with `letterSpacing = 0f` and register images into MapLibre's style store (`Spec / Map labels`, `Spec / Time transitions`).
- `onTap` hit-tests rendered event and place symbol layers and emits `MapTargetRef`.
- `onCameraChange` reports camera updates (`MapCameraSnapshot`) for scale-bar calculation without writing pan/zoom into saved session state.
- `onCamera` receives a `MapCamera` after every style load, the same instance each time. Its `animateTo` runs on the main thread whatever the caller's dispatcher, suspends until MapLibre's animation ends, and ends with `CancellationException` (not an error) if it is cancelled: by the calling coroutine (which also stops the animation) or by MapLibre, for example when a gesture interrupts a camera path.
- `onEvent` receives `FullyRendered` when a render finishes fully and `FrameRendered` after every frame.

`SeerahMap` has no unit test: MapLibre's native view does not run under Robolectric. It is checked on devices in the map trial.

## What is not here

- The module holds no trial code: the trial screen, its files and its measurements live in the app's `benchmark` build type.

## Test

```sh
cd android && ./gradlew :core:map:check
```
