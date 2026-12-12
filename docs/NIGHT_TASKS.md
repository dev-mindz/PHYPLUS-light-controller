# Test notes from Thomas (S21, Pre 0.19.32), worked through on feature/material3-expressive

Styling
- [x] 1. Scan chip uses the accent colour (the dot still shows the link state)
- [x] 2. Selected lamp tiles are tinted with the lamp's light colour, not the accent
- [x] 3. No lightning emoji on the Effects button
- [x] 4. Sheet tabs: rounded press/focus state instead of a square block
- [x] 5. Morse: the Sending card is gone; the preview card shows the text being sent

Bugs
- [x] 6. Rotation: the portrait lock is removed (config changes handled, no restart)
- [x] 7. Gesture tips are a one-time dialog, so they no longer squash the lamp grid
- [x] 8. Select all toggles; no lamp selected is allowed
- [x] 9. Scrolling over an effect tile no longer starts it (starts after 120 ms still, or on a tap)
- [x] 10. The sheet reopens on the running effect's tab, otherwise on the last used tab
- [x] 11. Pulse: the frames sent are smooth on both lamps (PulseTest); the preview dots now fade continuously instead of jumping between an "off" and an "on" look

Features
- [x] 12. Sync chip next to "2 of 2" when the lamps show different light
- [x] 13. Pads strobe uses the Rapid strobe rhythm (strobeFlashMs); its slider shows that flash rate
- [x] 14. Music: Hit length slider (60-800 ms), saved
