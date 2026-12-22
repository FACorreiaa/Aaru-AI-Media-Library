import type { VoidProps } from 'solid-js'
import { splitProps, type ComponentProps, type ValidComponent } from 'solid-js'
import { Slider as SliderPrimitive } from '@kobalte/core/slider'

import type { VariantProps } from 'cva'

import { cva, cx } from '~/lib/cva'

export type SliderProps<T extends ValidComponent = 'div'> = ComponentProps<
  typeof SliderPrimitive<T>
>

export const Slider = <T extends ValidComponent = 'div'>(
  props: SliderProps<T>,
) => {
  const [, rest] = splitProps(props as SliderProps, ['class'])

  return (
    <SliderPrimitive
      data-slot="slider"
      class={cx(
        'relative flex w-full touch-none flex-col items-center gap-2 select-none data-[disabled]:opacity-50 data-[orientation=vertical]:h-full data-[orientation=vertical]:min-h-44 data-[orientation=vertical]:w-auto',
        props.class,
      )}
      {...rest}
    />
  )
}

export const sliderTrackVariants = cva({
  base: 'bg-muted relative rounded-full data-[orientation=horizontal]:h-1.5 data-[orientation=horizontal]:w-full data-[orientation=vertical]:h-[inherit] data-[orientation=vertical]:min-h-[inherit] data-[orientation=vertical]:w-1.5',
  variants: {
    variant: {
      default: '',
      // Aaru: a 44px band around the line takes the pointer (LIB-009).
      rating:
        "cursor-pointer bg-line before:absolute before:-inset-x-3 before:-inset-y-5 before:content-['']",
    },
  },
  defaultVariants: { variant: 'default' },
})

export type SliderTrackProps<T extends ValidComponent = 'div'> = ComponentProps<
  typeof SliderPrimitive.Track<T>
> &
  VariantProps<typeof sliderTrackVariants>

export const SliderTrack = <T extends ValidComponent = 'div'>(
  props: SliderTrackProps<T>,
) => {
  const [, rest] = splitProps(props as SliderTrackProps, ['class', 'variant'])

  return (
    <SliderPrimitive.Track
      data-slot="slider-track"
      class={sliderTrackVariants({
        variant: props.variant,
        class: props.class,
      })}
      {...rest}
    />
  )
}

export const sliderFillVariants = cva({
  base: 'bg-primary absolute rounded-full data-[orientation=horizontal]:h-full data-[orientation=vertical]:w-full',
  variants: {
    variant: {
      default: '',
      /** Aaru: gold, and nothing while there is no value (`data-empty`). */
      rating: 'bg-gold data-[empty=true]:invisible',
    },
  },
  defaultVariants: { variant: 'default' },
})

export type SliderFillProps<T extends ValidComponent = 'div'> = VoidProps<
  ComponentProps<typeof SliderPrimitive.Fill<T>>
> &
  VariantProps<typeof sliderFillVariants>

export const SliderFill = <T extends ValidComponent = 'div'>(
  props: SliderFillProps<T>,
) => {
  const [, rest] = splitProps(props as SliderFillProps, ['class', 'variant'])

  return (
    <SliderPrimitive.Fill
      data-slot="slider-fill"
      class={sliderFillVariants({ variant: props.variant, class: props.class })}
      {...rest}
    />
  )
}

export const sliderThumbVariants = cva({
  base: 'border-primary bg-background size-4 rounded-full border transition-[color,box-shadow] hover:ring-4 hover:ring-accent/20 disabled:pointer-events-none disabled:opacity-50 data-[orientation=horizontal]:-top-1 data-[orientation=vertical]:-left-1',
  variants: {
    variant: {
      default: '',
      /** Aaru: a gold knob, hollow and quiet while there is no value (`data-empty`). */
      rating:
        'size-6 cursor-grab border-2 border-gold bg-gold hover:ring-gold/20 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring active:cursor-grabbing data-[empty=true]:border-muted data-[empty=true]:bg-paper data-[orientation=horizontal]:-top-[9px]',
    },
  },
  defaultVariants: { variant: 'default' },
})

export type SliderThumbProps<T extends ValidComponent = 'span'> = VoidProps<
  ComponentProps<typeof SliderPrimitive.Thumb<T>>
> &
  VariantProps<typeof sliderThumbVariants>

export const SliderThumb = <T extends ValidComponent = 'span'>(
  props: SliderThumbProps<T>,
) => {
  const [, rest] = splitProps(props as SliderThumbProps, ['class', 'variant'])

  return (
    <SliderPrimitive.Thumb
      data-slot="slider-thumb"
      class={sliderThumbVariants({
        variant: props.variant,
        class: props.class,
      })}
      {...rest}
    >
      {/* Aaru: the hidden native input, which touch screen readers adjust, says what the thumb says. */}
      <SliderPrimitive.Input
        {...(rest['aria-valuetext'] !== undefined && {
          'aria-valuetext': rest['aria-valuetext'],
        })}
      />
    </SliderPrimitive.Thumb>
  )
}

export type SliderGroupProps = ComponentProps<'div'>

export const SliderGroup = (props: SliderGroupProps) => {
  const [, rest] = splitProps(props, ['class'])

  return (
    <div
      data-slot="slider-group"
      class={cx('flex w-full justify-between', props.class)}
      {...rest}
    />
  )
}

export type SliderLabelProps<T extends ValidComponent = 'label'> =
  ComponentProps<typeof SliderPrimitive.Label<T>>

export const SliderLabel = <T extends ValidComponent = 'label'>(
  props: SliderLabelProps<T>,
) => {
  const [, rest] = splitProps(props as SliderLabelProps, ['class'])

  return (
    <SliderPrimitive.Label
      data-slot="slider-label"
      class={cx('text-sm font-medium select-none', props.class)}
      {...rest}
    />
  )
}

export type SliderValueLabelProps<T extends ValidComponent = 'div'> =
  ComponentProps<typeof SliderPrimitive.ValueLabel<T>>

export const SliderValueLabel = <T extends ValidComponent = 'div'>(
  props: SliderValueLabelProps<T>,
) => {
  const [, rest] = splitProps(props as SliderValueLabelProps, ['class'])

  return (
    <SliderPrimitive.ValueLabel
      data-slot="slider-value-label"
      class={cx('text-sm font-medium select-none', props.class)}
      {...rest}
    />
  )
}

export type SliderDescriptionProps<T extends ValidComponent = 'div'> =
  ComponentProps<typeof SliderPrimitive.Description<T>>

export const SliderDescription = <T extends ValidComponent = 'div'>(
  props: SliderDescriptionProps<T>,
) => {
  const [, rest] = splitProps(props as SliderDescriptionProps, ['class'])

  return (
    <SliderPrimitive.Description
      data-slot="slider-description"
      class={cx('text-muted-foreground text-sm', props.class)}
      {...rest}
    />
  )
}

export type SliderErrorMessageProps<T extends ValidComponent = 'div'> =
  ComponentProps<typeof SliderPrimitive.ErrorMessage<T>>

export const SliderErrorMessage = <T extends ValidComponent = 'div'>(
  props: SliderErrorMessageProps<T>,
) => {
  const [, rest] = splitProps(props as SliderErrorMessageProps, ['class'])

  return (
    <SliderPrimitive.ErrorMessage
      data-slot="slider-ErrorMessage"
      class={cx('text-destructive text-sm', props.class)}
      {...rest}
    />
  )
}
