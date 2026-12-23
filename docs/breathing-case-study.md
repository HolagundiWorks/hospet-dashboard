# Breathing exercises: case study

Question: which paced breathing exercises should the Health screen offer for focus, for calming down and for everyday practice, and how should they be animated?

## What the sources say

- **Cyclic sighing** (two inhales, then a long exhale). In a remote randomized trial of 111 healthy volunteers practising five minutes a day for a month, it gave the largest daily gain in positive affect and lowered resting breathing rate more than the other groups. Heart rate did not change. Mood and anxiety were self-reported, and the authors call the result preliminary. Sources: [Stanford Medicine](https://med.stanford.edu/news/insights/2023/02/cyclic-sighing-can-help-breathe-away-anxiety.html), [Balban et al., Cell Reports Medicine 2023](https://pubmed.ncbi.nlm.nih.gov/36630953/).
- **Slow breathing near 6 breaths a minute.** Reviews report short-term cardiovascular effects and a modest reduction in negative emotion; long-term benefit is not settled. Sources: [meta-analysis, Mindfulness 2023](https://link.springer.com/article/10.1007/s12671-023-02294-2), [review of slow breathing, 2018](https://pubmed.ncbi.nlm.nih.gov/30245619/).
- **Box breathing** (equal in, hold, out, hold) is widely taught for concentration. We found no good evidence that it improves focus or attention. It is offered as a simple counting exercise, not as a proven one.

This was a short desk review: search summaries and two news articles about the trial, not the full papers.

## What we built

| Exercise | Pattern (seconds) | Length | Animation |
|---|---|---|---|
| Focus | in 4, hold 4, out 4, hold 4 | 4 min | circle with a dot walking the four sides of a square |
| Calm down | in 3, sip in 1, out 6, rest 1 | about 5 min | circle that fills in two steps and empties slowly |
| Everyday | in 5, out 5 | 5 min | circle that swells and settles |

The second-by-second timings for the sigh are our choice; the articles give the order of breaths, not durations.

## Design rules

- The circle's size follows the breath, so the screen can be followed from the corner of the eye. The phase name and a countdown sit in the middle.
- One dial holds the three exercises as concentric rings: swipe to choose, tap to open.
- Ten seconds of written instructions before starting (tap to skip), whole breaths only, tap to pause, and a pause when the screen loses focus.
- A light tick at each change of phase, so the eyes can be closed.
- The screen stays on only while a session is running.
- Every session shows: breathe gently, stop if dizzy, never while driving. No forceful or rapid breathing is offered.
