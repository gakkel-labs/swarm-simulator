# Sonar detection: one chance per pass, not per ping

> How the simulator decides that a detection drone sees the wreck, and why it does not draw a
> chance at each sonar ping (#179).
> Version française : [`05-sensor-detection.fr.md`](05-sensor-detection.fr.md).

---

## 1. What a real sonar does

A sonar sends a sound pulse (a **ping**), waits for the echo to come back, then sends the next one.
Sound travels at about 1,500 m/s in water, so the wait depends on the range:

| Range | Round trip | Pings per second (about) |
|---|---|---|
| 50 m (one side of the side-scan sonar) | 100 m ÷ 1,500 m/s ≈ 0.07 s | 15 |
| 120 m (forward imaging sonar) | 240 m ÷ 1,500 m/s ≈ 0.16 s | 6 |

Each ping lights up a thin line of seabed. The image is made of hundreds of pings stacked
together. At 1.5 m/s, a torpedo drone makes about ten pings per meter.

## 2. Why the simulator does not draw a chance per ping

On a detection drone, the operator or recognition software spots the wreck on the whole image. One
ping alone detects nothing.

The pings of one pass are not independent. If the wreck is half buried, or seen from a bad angle,
all the pings of that pass miss it together. One draw per ping, even with a small chance, would
push the total chance close to 1 after a few meters. The simulator would find the wreck far more
often than at sea.

## 3. The search theory model

The US Navy laid the bases of **search theory** during the Second World War (B. O. Koopman,
*Search and Screening*, 1946). Rescue centers still use it to plan searches at sea.

It describes a sensor by its **lateral range curve**: the chance to detect an object in **one
pass**, by its distance from the sensor's track. The simulator describes each search sensor with
this curve, in the drone catalog (`detectionCurve`).

For the side-scan sonar of the torpedo drone (ADR-0011):

```
detection chance
 0.9 |          ___________
     |         |           \
     |         |            \
   0 |_________|             \______
     0        15            35   50   distance to the side (m)
        nadir gap     flat      slope
```

- from 0 to 15 m: nothing, this is the gap under the drone (the **nadir**);
- from 15 to 35 m: 0.9;
- from 35 to 50 m: the chance falls in a straight line to 0.

The area under the curve gives the **effective sweep width** of the sensor. Here, for both sides:
2 × (0.9 × 20 m + 0.9 × 15 m ÷ 2) ≈ 50 m. The band seen is 70 m wide (2 × 35 m), but the sonar
sweeps the same as 50 m of seabed seen for sure. This number is the one that matters to space the
lines of a search.

## 4. What the engine does

The domain service `SensorDetection` gives the chance of the sensor at the end of each simulation
step. The engine draws it with the detection generator of the drone, from the scenario seed: the
same seed finds or misses the wreck at the same time (ADR-0010), and losing a drone does not change
the draws of the others (ADR-0028).

The drone only receives the result, a measure: echo or no echo. Its onboard software then decides
to report a contact. For now every echo is a contact. The drone never gets the position of the
wreck, nor the chance to see it ([ADR-0016](adr/0016-what-the-engine-knows-and-what-a-drone-knows.md)).

### The drone always points somewhere

A real drone always knows its heading, from its compass or its inertial unit, even when it stops
or dives. The engine keeps this true heading for each drone: in a scoring, the drone carrier
draws it on board and the search turns it within the turn rate; in the demo, a drone points
where it goes and keeps its last heading when it stops. The sensors read this heading. The
engine never guesses it from the move. Later, the estimated position of a drone (dead
reckoning, #209) will start from this true heading.

### Side-scan sonar: one pass, one draw

The beam is a line across the drone. The wreck has a chance in the step where the drone's move
takes this line over it. The chance is read on the curve, at the wreck's distance to the side. A
drone that turns on the spot does not count: no seabed went under it. A drone pushed back by a
wall still counts: its beam went over the wreck, backwards.

### Forward imaging sonar: one look, one chance

The small 4-thruster drone sees a 130° fan in front of it, up to 120 m. The image gets sharper as
it comes closer. The curve gives 0.9 up to 60 m, then a fall to 0 at 120 m.

Two simple rules are wrong:

- **one draw when the wreck comes into the fan**: a drone coming head-on sees the wreck come in at
  119 m, where the chance is about 1 %. It almost always misses, then passes over the wreck with no
  new draw;
- **one draw at each step**: a drone that stays 100 s in front of the wreck draws 100 times at 0.9
  and finds it for sure.

So the engine counts by **look**. A look starts when the wreck comes within range and lasts while
it stays there. Over the whole look, the chance to find the wreck is the **best chance reached**.
To draw it step by step, the engine draws only the new part:

| Step | Chance of the sensor | Best before | Chance drawn at this step |
|---|---|---|---|
| 1 | 0.5 | 0 | 0.5 |
| 2 | 0.9 | 0.5 | (0.9 − 0.5) ÷ (1 − 0.5) = 0.8 |
| 3 | 0.9 | 0.9 | 0 |
| 4 | 0.6 | 0.9 | 0 |

If the draws of steps 1 and 2 miss, the look misses with a chance of 0.5 × 0.2 = 0.1. So it finds
the wreck with a chance of 0.9, whatever the number of steps. The value object `SensorLook` does
this computation.

For both sonars, a wreck further below the drone than the sensor range is not seen.

### Coverage: the same question, for the whole seabed

To say "the wreck is not here", the operator needs to know how much seabed was seen. The engine
cuts the search area into cells of about 10 m. At each step, it asks for the center of each cell
near a drone: would the sensor have had a chance to see a wreck lying there? If so, the cell is
covered, once and for all. The nadir gap is not covered until another pass sees it.

The coverage is the share of covered cells. It uses the shape of the sensor but draws nothing at
random: a covered cell can still hide a wreck that the draw missed. When the coverage reaches
the threshold of the mission, 95% by default, the operator can say that the wreck is not here. The
drones still go on searching while there is time, up to the **stop coverage**, 99% by default
([ADR-0015](adr/0015-coverage-and-end-of-the-search.md)).

## 5. What the model leaves out

- **Repeated passes**: each new pass gives an independent chance. At sea, a buried wreck stays hard
  to see at every pass.
- **Real seabed**: relief, acoustic shadows and sea state do not count yet. They come with the real
  seabed, in Step 3.5.
- **Slant range**: the range is checked on two axes, the height and the horizontal distance, not
  as one 3D distance. On a flat seabed at working altitude the gap is small. The real seabed
  brings the slant range (#188).
- **Turns**: a pass made in a hard turn keeps its full chance. At sea, turn data is thrown away
  (#210).
- **False contacts**: a rock that looks like a wreck. They come with #189.

## 6. Where to look in the code

| Concept | Class |
|---|---|
| Lateral range curve | `domain/DetectionCurve` |
| Chance at the end of a step | `domain/SensorDetection` |
| Shape of each sensor during a step | `domain/SensorSweep` |
| Grid of the covered seabed | `domain/SeabedCoverage` |
| One chance per look | `domain/SensorLook` |
| True heading of each drone | `simulation/DroneOperations.headingOf` |
| Position and heading at one moment | `domain/DronePose` |
| Draw with the detection generator of the drone | `simulation/SimulatedSensors` |
| Measure given to the drone | `domain/onboard/SensorMeasure` |
| Decision to report a contact | `domain/onboard/OnboardSoftware` |

See also [ADR-0011](adr/0011-model-assumptions-and-scale.md) (scale and sensors) and the
[drone catalog](drone-catalog.md).
