using System;
using System.Threading;
using System.Threading.Tasks;
using Gakkel.Swarm.Contracts.V1;
using Grpc.Core;
using UnityEngine;

namespace Gakkel.Swarm.Unity
{
    public class WorldStateReceiver : MonoBehaviour
    {
        [Tooltip("Use http:// (cleartext H2) for local dev; https:// requires a TLS cert.")]
        [SerializeField] private string serverAddress = SwarmServerChannel.DefaultAddress;
        [SerializeField] private float retryDelaySeconds = 3f;
        [SerializeField] private SwarmVisualizer visualizer;
        [SerializeField] private TargetRenderer targetRenderer;

        private const string ClientId = "unity-client";

        private CancellationTokenSource _cancellationTokenSource;

        // Raised on the main thread for each WorldState. Lets another scene draw the swarm its own way
        // and leave the two renderer fields empty (see Assets/Christmas).
        public event Action<WorldState> WorldStateReceived;

        private void Start()
        {
            _cancellationTokenSource = new CancellationTokenSource();

            var receiveTask = ReceiveLoopAsync(_cancellationTokenSource.Token);
            receiveTask.ContinueWith(
                task => Debug.LogException(task.Exception?.InnerException ?? task.Exception, this),
                TaskContinuationOptions.OnlyOnFaulted);
        }

        private async Task ReceiveLoopAsync(CancellationToken cancellationToken)
        {
            var client = new SwarmObserver.SwarmObserverClient(SwarmServerChannel.For(serverAddress));

            while (!cancellationToken.IsCancellationRequested)
            {
                try
                {
                    using var call = client.SubscribeWorldState(
                        new SubscribeRequest { ClientId = ClientId },
                        cancellationToken: cancellationToken);

                    await foreach (var worldState in call.ResponseStream.ReadAllAsync(cancellationToken))
                    {
                        var snapshot = worldState;
                        MainThreadDispatcher.Enqueue(() => OnWorldStateReceived(snapshot));
                    }
                }
                catch (RpcException ex) when (ex.StatusCode == StatusCode.Cancelled)
                {
                    // Normal stop via OnDestroy — no log needed.
                    return;
                }
                catch (RpcException ex) when (
                    ex.StatusCode == StatusCode.Unavailable ||
                    ex.StatusCode == StatusCode.Unknown ||
                    ex.StatusCode == StatusCode.Internal)
                {
                    MainThreadDispatcher.Enqueue(() =>
                        Debug.LogWarning($"[gRPC] Server disconnected ({ex.StatusCode}). Retrying in {retryDelaySeconds}s..."));
                    await Task.Delay(TimeSpan.FromSeconds(retryDelaySeconds), cancellationToken);
                }
                catch (Exception ex)
                {
                    MainThreadDispatcher.Enqueue(() =>
                        Debug.LogError($"[gRPC] Unrecoverable stream error:\n{ex}"));
                    return;
                }
            }
        }

        private void OnWorldStateReceived(WorldState worldState)
        {
            // No "?." here: an empty Inspector field is a fake null that "?." does not see.
            if (visualizer != null) visualizer.Apply(worldState);
            if (targetRenderer != null) targetRenderer.Apply(worldState.SearchStatus);
            WorldStateReceived?.Invoke(worldState);
        }

        private void OnDestroy()
        {
            _cancellationTokenSource?.Cancel();
            _cancellationTokenSource?.Dispose();
            // The channel is shared (SwarmServerChannel) and closed when the application quits.
        }
    }
}
