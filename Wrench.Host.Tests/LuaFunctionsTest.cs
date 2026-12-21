using System.Runtime.CompilerServices;
using Microsoft.VisualStudio.TestTools.UnitTesting;
using Wrench.Host.Lua;

namespace Wrench.Host.Tests;

[TestClass]
public class LuaFunctionsTest
{
    [TestMethod]
    public unsafe void Release_Only_Unroots_The_Requested_Callback()
    {
        // Enter the same unmanaged callback as WrenchNative.releaseFunction.
        // Release only uses the id, so no JVM or JNI environment is needed.
        delegate* unmanaged<nint, nint, long, void> release = &LuaFunctions.Release;
        var first = RegisterCallback();
        var second = RegisterCallback();
        try
        {
            GC.Collect();
            Assert.IsTrue(first.Callback.IsAlive);
            Assert.IsTrue(second.Callback.IsAlive);

            release(0, 0, first.Id);
            release(0, 0, first.Id);
            GC.Collect();
            Assert.IsFalse(first.Callback.IsAlive);
            Assert.IsTrue(second.Callback.IsAlive);
        }
        finally
        {
            release(0, 0, first.Id);
            release(0, 0, second.Id);
        }
    }

    // Keep the delegate off the test's stack and avoid compiler-cached static lambdas.
    [MethodImpl(MethodImplOptions.NoInlining)]
    private static (long Id, WeakReference Callback) RegisterCallback()
    {
        var captured = new object();
        Func<object> callback = () => captured;
        return (LuaFunctions.Register(null, callback), new WeakReference(callback));
    }
}
