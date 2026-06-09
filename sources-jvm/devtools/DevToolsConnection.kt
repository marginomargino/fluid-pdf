package io.fluidsonic.pdf

import com.github.kklisura.cdt.protocol.commands.Page as LegacyPage
import com.github.kklisura.cdt.protocol.events.page.*
import com.github.kklisura.cdt.protocol.support.types.*
import com.github.kklisura.cdt.protocol.types.page.*
import com.github.kklisura.cdt.services.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*


internal class DevToolsConnection(
	private val legacyService: ChromeDevToolsService,
) {

	val page = Page()


	suspend fun close() {
		withContext(Dispatchers.IO) {
			legacyService.close()
		}
	}


	inner class Page : Wrapper<LegacyPage>(legacyService.page) {

		suspend fun enable() {
			command { enable() }
		}


		suspend fun getFrameTree(): FrameTree =
			command { frameTree }


		/**
		 * Eagerly registers a listener for the next `Page.loadEventFired` event and returns a receiver
		 * that can be awaited after the triggering command has been issued.
		 *
		 * Use this instead of `events { onLoadEventFired(it) }.first()`: the cold flow returned by `events`
		 * only registers the underlying CDT listener at subscription time, so any event that arrives between
		 * the triggering command (e.g. [setDocumentContent]) returning and the `.first()` collector starting
		 * is lost — the CDT client buffers no events. Chrome 147+ can emit `loadEventFired` before the
		 * `setDocumentContent` response returns for HTML with no subresources, making the race trip
		 * intermittently.
		 *
		 * Pattern:
		 * ```
		 * val loadEvent = page.nextLoadEvent()
		 * try {
		 *     page.setDocumentContent(frameId, html)
		 *     withTimeout(30.seconds) { loadEvent.await() }
		 * }
		 * finally {
		 *     loadEvent.unsubscribe()
		 * }
		 * ```
		 */
		fun nextLoadEvent(): EventReceiver<LoadEventFired> =
			nextEvent { onLoadEventFired(it) }


		suspend fun printToPdf(
			landscape: Boolean,
			displayHeaderFooter: Boolean,
			printBackground: Boolean,
			scale: Double,
			paperWidth: Double,
			paperHeight: Double,
			marginTop: Double,
			marginBottom: Double,
			marginLeft: Double,
			marginRight: Double,
			pageRanges: String,
			ignoreInvalidPageRanges: Boolean,
			headerTemplate: String,
			footerTemplate: String,
			preferCSSPageSize: Boolean,
			transferMode: PrintToPDFTransferMode,
		): PrintToPDF =
			command {
				printToPDF(
					landscape,
					displayHeaderFooter,
					printBackground,
					scale,
					paperWidth,
					paperHeight,
					marginTop,
					marginBottom,
					marginLeft,
					marginRight,
					pageRanges,
					ignoreInvalidPageRanges,
					headerTemplate,
					footerTemplate,
					preferCSSPageSize,
					transferMode,
				)
			}


		suspend fun setDocumentContent(frameId: String, html: String) {
			command { setDocumentContent(frameId, html) }
		}
	}


	abstract class Wrapper<Domain>(
		private val domain: Domain,
	) {

		protected suspend inline fun <Result> command(crossinline command: Domain.() -> Result): Result =
			withContext(Dispatchers.IO) {
				domain.command()
			}


		protected inline fun <Event : Any> events(
			crossinline listen: Domain.(EventHandler<Event>) -> EventListener,
		): Flow<Event> =
			callbackFlow {
				val listener = domain.listen { event ->
					runBlocking { channel.send(event) }
				}

				awaitClose { listener.unsubscribe() }
			}


		/**
		 * Registers a CDT event listener synchronously and returns a receiver whose `await()` resolves with
		 * the first event the listener observes. Use this when you must register before issuing a command
		 * that may cause the event to fire — see [Page.nextLoadEvent] for the motivating case.
		 *
		 * The listener stays registered after [EventReceiver.await] completes; call
		 * [EventReceiver.unsubscribe] from a `finally` block to release it.
		 */
		protected inline fun <Event : Any> nextEvent(
			crossinline listen: Domain.(EventHandler<Event>) -> EventListener,
		): EventReceiver<Event> {
			val deferred = CompletableDeferred<Event>()
			val listener = domain.listen { event ->
				deferred.complete(event)
			}
			return EventReceiver(deferred, listener)
		}
	}
}


/**
 * Awaitable handle for a CDT event listener registered eagerly via [DevToolsConnection.Wrapper.nextEvent].
 * Call [await] to suspend until the first event arrives, then [unsubscribe] (typically from a `finally`
 * block) to release the listener.
 */
internal class EventReceiver<Event : Any> internal constructor(
	private val deferred: CompletableDeferred<Event>,
	private val listener: EventListener,
) {

	/** Suspends until the listener observes its first event and returns it. */
	suspend fun await(): Event = deferred.await()


	/** Releases the underlying CDT listener. Safe to call multiple times. */
	fun unsubscribe() {
		runCatching { listener.unsubscribe() }
	}
}
