using System;
using System.Collections.Generic;
using UnityEngine;
using UnityEngine.InputSystem;

namespace Gakkel.Swarm.Unity.Christmas
{
    /// <summary>
    /// Camera of the Christmas scene.
    /// - Overview: looks at the whole band in front of the moon, and swings slowly from side to side.
    /// - Follow: flies behind one sleigh.
    /// Same keys as the main scene: F = overview or follow, N = next sleigh (Shift+N = previous),
    /// R = reset, right mouse button = turn, wheel = zoom.
    /// </summary>
    public class ChristmasCamera : MonoBehaviour
    {
        [SerializeField] private ChristmasSwarm swarm;
        [SerializeField] private ChristmasNight night;

        [Header("Overview")]
        [SerializeField] private float overviewDistance = 60f;
        [SerializeField] private float swingDegrees = 16f;
        [SerializeField] private float swingPeriodSeconds = 50f;
        [Tooltip("The camera looks a bit higher (minus) or lower (plus) than flat.")]
        [SerializeField] private float overviewPitchDegrees = -2f;

        [Header("Follow a sleigh")]
        [SerializeField] private float followDistance = 9f;
        [SerializeField] private float followHeight = 3.2f;
        [SerializeField] private float followLookAhead = 4f;

        [Header("Mouse")]
        [SerializeField] private float mouseSensitivity = 0.3f;
        [SerializeField] private float zoomPerNotch = 0.1f;

        private const float MinZoom = 0.3f;
        private const float MaxZoom = 3f;
        private const float MaxPitchDegrees = 80f;
        // Less than in the overview: the camera already looks down at the sleigh, and past the vertical it would flip.
        private const float MaxFollowPitchDegrees = 60f;
        private const float CentreSharpness = 1.5f;
        private const float FollowSharpness = 3f;

        private readonly List<string> _sortedIds = new();
        private string _followedId; // null = overview
        private Vector3 _smoothCentre;
        private float _yawOffset;
        private float _pitchOffset;
        private float _zoom = 1f;

        private void Start()
        {
            _smoothCentre = swarm.Centre;
            ShowOverview();
            night.StartSnow(transform);
        }

        // After Update, so the sleighs have already moved in this frame.
        private void LateUpdate()
        {
            ReadKeyboard(Keyboard.current);
            ReadMouse(Mouse.current);

            _smoothCentre = Vector3.Lerp(_smoothCentre, swarm.Centre, Smoothing(CentreSharpness));
            if (_followedId != null && swarm.Teams.TryGetValue(_followedId, out var followed))
            {
                Follow(followed.transform);
                return;
            }
            _followedId = null; // the followed sleigh may be gone
            ShowOverview();
        }

        private void ReadKeyboard(Keyboard keyboard)
        {
            if (keyboard == null) return;
            if (keyboard.fKey.wasPressedThisFrame)
            {
                if (_followedId == null) FollowNeighbour(1);
                else _followedId = null;
                ResetView();
            }
            if (keyboard.nKey.wasPressedThisFrame && _followedId != null)
                FollowNeighbour(keyboard.shiftKey.isPressed ? -1 : 1);
            if (keyboard.rKey.wasPressedThisFrame) ResetView();
        }

        private void ReadMouse(Mouse mouse)
        {
            if (mouse == null) return;
            if (mouse.rightButton.isPressed)
            {
                var delta = mouse.delta.ReadValue();
                _yawOffset += delta.x * mouseSensitivity;
                _pitchOffset = Mathf.Clamp(_pitchOffset - delta.y * mouseSensitivity, -MaxPitchDegrees, MaxPitchDegrees);
            }
            float scroll = mouse.scroll.ReadValue().y;
            if (!Mathf.Approximately(scroll, 0f))
                _zoom = Mathf.Clamp(_zoom * (1f - Mathf.Sign(scroll) * zoomPerNotch), MinZoom, MaxZoom);
        }

        private void ResetView()
        {
            _yawOffset = 0f;
            _pitchOffset = 0f;
            _zoom = 1f;
        }

        // Sorted ids, so that N always goes through the sleighs in the same order.
        private void FollowNeighbour(int step)
        {
            _sortedIds.Clear();
            _sortedIds.AddRange(swarm.Teams.Keys);
            if (_sortedIds.Count == 0) return;
            _sortedIds.Sort(StringComparer.Ordinal);
            int currentIndex = _followedId == null ? -1 : _sortedIds.IndexOf(_followedId);
            _followedId = _sortedIds[(currentIndex + step + _sortedIds.Count) % _sortedIds.Count];
        }

        private void ShowOverview()
        {
            float swing = Mathf.Sin(Time.time * 2f * Mathf.PI / swingPeriodSeconds) * swingDegrees;
            float moonYaw = Quaternion.LookRotation(night.MoonDirection).eulerAngles.y;
            var rotation = Quaternion.Euler(overviewPitchDegrees + _pitchOffset, moonYaw + swing + _yawOffset, 0f);
            var position = _smoothCentre - rotation * Vector3.forward * (overviewDistance * _zoom);
            transform.SetPositionAndRotation(AboveCity(position), rotation);
        }

        private void Follow(Transform sleigh)
        {
            float pitch = Mathf.Clamp(_pitchOffset, -MaxFollowPitchDegrees, MaxFollowPitchDegrees);
            var heading = Quaternion.Euler(pitch, sleigh.eulerAngles.y + _yawOffset, 0f);
            var wantedPosition = sleigh.position
                                 + heading * new Vector3(0f, followHeight, -followDistance) * _zoom;
            var lookTarget = sleigh.position + heading * Vector3.forward * followLookAhead;
            transform.position = Vector3.Lerp(transform.position, AboveCity(wantedPosition), Smoothing(FollowSharpness));
            transform.rotation = Quaternion.Slerp(transform.rotation,
                                                  Quaternion.LookRotation(lookTarget - transform.position),
                                                  Smoothing(FollowSharpness));
        }

        private Vector3 AboveCity(Vector3 position)
            => new(position.x, Mathf.Max(position.y, swarm.LowestViewHeight), position.z);

        private static float Smoothing(float sharpness)
            => ChristmasMaterials.SmoothingFactor(sharpness, Time.deltaTime);
    }
}
