import { Link } from '@tanstack/solid-router'
import { For, Show, children, createSignal } from 'solid-js'
import type { JSX } from 'solid-js'
import { spoilerLabel } from '../../lib/board/model'
import { scoreLabel, scoreWords } from '../../lib/rating/model'
import type { BoardPost, UpvoteState } from '../../lib/board/model'
import { splitMentions, timeLabel } from '../../lib/groups/model'
import { kindOf } from '../../lib/library/model'
import { activityDay, inviterName, monogram } from '../../lib/social/model'
import { AddToLibrary } from '../AddToLibrary'
import { Poster } from '../Poster'
import { SpoilerVeil } from '../groups/SpoilerVeil'
import { Monogram } from '../groups/Monogram'
import { UpvoteButton } from './UpvoteButton'

/** "14:05" today, then "Yesterday", then "Wed 21 Oct": Lately's days, with today's time. */
export function postedLabel(iso: string): string {
  const day = activityDay(iso.slice(0, 10))
  return day === 'Today' ? timeLabel(iso) : day
}

/**
 * PostCard (BOARD-002): one post on the Board. Who and when, the title it is about with its
 * rating and "Add to my library", the words, then Upvote and the comment count. The card is not
 * a link, so its words stay selectable; the comment count and Open are. The poster is not a
 * link: the title page opens a library item, and a friend's title may not be one of yours. A
 * post that may spoil what the reader has not watched folds its words and rating behind the veil
 * until asked; the author never sees one, and only the author sees how it is marked.
 *
 * On its own page (`standalone`) it drops Open and the comment count (the thread's heading
 * holds it) for who upvoted, carries the post's menu beside the name, and an edit box in place
 * of its words while the author edits.
 */
export function PostCard(props: {
  post: BoardPost
  /** Handles that read as mentions: you, your friends and authors here, lowercased. */
  handles: ReadonlySet<string>
  myHandle?: string
  /** The post page: no links to itself; `beside` stands after Upvote instead. */
  standalone?: boolean
  beside?: JSX.Element
  /** On the title's own page: leave out the poster, name and Add, keep the rating. */
  hideTitle?: boolean
  /** Beside the name: the post's own menu (post page). */
  menu?: JSX.Element
  /** In place of the words while the author edits them (post page). */
  editor?: JSX.Element
  onUpvote?: (state: UpvoteState) => void
}) {
  const [shown, setShown] = createSignal(false)
  const veiled = () => props.post.veiled && !props.post.mine && !shown()
  const name = () => (props.post.mine ? 'You' : inviterName(props.post.author))
  // Resolved once each: reading a JSX prop twice would build it twice.
  const menu = children(() => props.menu)
  const editor = children(() => props.editor)
  const commentsLabel = () =>
    `${props.post.commentCount} ${props.post.commentCount === 1 ? 'comment' : 'comments'}`
  const segments = () =>
    splitMentions(props.post.body, props.handles, props.myHandle)

  return (
    <article
      aria-label={`Post by ${inviterName(props.post.author)}`}
      tabindex="-1"
      class="flex gap-3 py-5 outline-none"
    >
      <Show
        when={!props.post.mine}
        fallback={
          <span class="shrink-0 self-start">
            <Monogram
              text={monogram(props.post.author)}
              avatarUrl={props.post.author.avatarUrl}
            />
          </span>
        }
      >
        <Link
          to="/app/friends/$handle"
          params={{ handle: props.post.author.handle }}
          aria-label={inviterName(props.post.author)}
          class="shrink-0 self-start rounded-full"
        >
          <Monogram
            text={monogram(props.post.author)}
            avatarUrl={props.post.author.avatarUrl}
          />
        </Link>
      </Show>
      <div class="min-w-0 flex-1">
        <p class="flex flex-wrap items-baseline gap-x-2 text-sm leading-tight">
          <span class="font-semibold">{name()}</span>
          <Show when={props.post.author.displayName}>
            <span class="text-muted">@{props.post.author.handle}</span>
          </Show>
          <time
            datetime={props.post.createdAt}
            title={new Date(props.post.createdAt).toLocaleString()}
            class="text-xs text-muted tabular-nums"
          >
            {postedLabel(props.post.createdAt)}
          </time>
          <Show when={props.post.editedAt}>
            <span class="text-xs text-muted">Edited</span>
          </Show>
          <Show when={menu()}>
            <span class="ml-auto self-center">{menu()}</span>
          </Show>
        </p>

        <Show when={props.post.title}>
          {(t) => (
            <div class="mt-3 flex items-center gap-3">
              <Show when={!props.hideTitle}>
                <Poster
                  url={t().posterUrl}
                  kind={kindOf(t().type, t().isAnime)}
                  radius="thumb"
                  class="w-12 shrink-0"
                />
              </Show>
              <div class="min-w-0 flex-1 leading-tight">
                <Show when={!props.hideTitle}>
                  <p class="truncate font-display text-base font-medium">
                    {t().title}
                    <Show when={t().year}>
                      <span class="ml-1.5 font-sans text-sm font-normal text-muted tabular-nums">
                        {t().year}
                      </span>
                    </Show>
                  </p>
                </Show>
                <div class="mt-1 flex flex-wrap items-baseline gap-x-3 gap-y-0.5">
                  <Show when={props.post.rating !== undefined && !veiled()}>
                    <p class="text-base font-semibold tabular-nums">
                      <span aria-hidden="true">
                        {scoreLabel(props.post.rating!)}
                      </span>
                      <span class="sr-only">
                        Rated {scoreWords(props.post.rating)}
                      </span>
                    </p>
                  </Show>
                  <Show when={!props.post.mine && !props.hideTitle}>
                    <AddToLibrary title={t()} name={t().title} look="inline" />
                  </Show>
                </div>
                <Show
                  when={props.post.mine && spoilerLabel(props.post.spoiler)}
                >
                  {(label) => (
                    <p
                      title="Friends who haven't watched this far see it veiled. Only you see the mark."
                      class="mt-1 text-xs text-muted"
                    >
                      <span aria-hidden="true">◐ </span>
                      {label()}
                    </p>
                  )}
                </Show>
              </div>
            </div>
          )}
        </Show>

        <Show when={!editor()} fallback={<div class="mt-2">{editor()}</div>}>
          <Show
            when={!veiled()}
            fallback={
              <div class="mt-3">
                <SpoilerVeil onShow={() => setShown(true)} />
              </div>
            }
          >
            <p class="mt-2 text-md leading-relaxed break-words whitespace-pre-wrap">
              <For each={segments()}>
                {(segment) =>
                  segment.kind === 'text' || segment.handle === 'aaru' ? (
                    segment.text
                  ) : (
                    <span
                      class={`rounded px-0.5 font-medium text-accent ${segment.me ? 'bg-accent/20' : 'bg-accent/10'}`}
                    >
                      {segment.text}
                    </span>
                  )
                }
              </For>
            </p>
          </Show>
        </Show>

        <div class="mt-3 flex items-center gap-2">
          <UpvoteButton
            postId={props.post.id}
            upvotes={props.post.upvotes}
            upvotedByMe={props.post.upvotedByMe}
            onChange={props.onUpvote}
          />
          <Show when={!props.standalone} fallback={props.beside}>
            <Link
              to="/app/friends/posts/$postId"
              params={{ postId: props.post.id }}
              aria-label={commentsLabel()}
              class="inline-flex min-h-8 items-center gap-1.5 rounded-full bg-surface px-3 text-xs font-semibold text-muted tabular-nums hover:text-ink"
            >
              <span aria-hidden="true">💬</span>
              {props.post.commentCount}
            </Link>
            <Link
              to="/app/friends/posts/$postId"
              params={{ postId: props.post.id }}
              class="ml-auto rounded-full px-2 py-1 text-xs font-medium text-muted hover:text-ink"
            >
              Open<span class="sr-only"> post</span>
            </Link>
          </Show>
        </div>
      </div>
    </article>
  )
}
